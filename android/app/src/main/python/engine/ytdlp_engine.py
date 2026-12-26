# -*- coding: utf-8 -*-
"""Glimmer 的 yt-dlp 薄封装（MIT）。

设计（M2）：
- parse_json(url) -> JSON：调 yt-dlp 只解析不下载，返回统一结果（标题/平台/作者/时长/清晰度/大小估计）。
- start_download(task_id, url, options_json, out_dir, ffmpeg_path)：起一个 Python 线程用 yt-dlp 下载（视频 = 最佳视频+最佳音频并合并成 MP4；仅音频 = 最佳音频原样保存）。
- task_status(task_id) -> JSON：Kotlin 侧每 ~350ms 轮询一次进度/状态（不依赖 Python 回调 Java，稳定）。
- cancel(task_id)：在 progress hook 里抛 DownloadCancelled 中止。
- cleanup(task_id)：清掉任务状态（文件由 Kotlin 侧删）。
"""
import json
import os
import re
import threading

_TASKS = {}
_LOCK = threading.Lock()

_PLATFORM_NAMES = {
    'bilibili': 'B站', 'bilibiliie': 'B站', 'bilisn': 'B站', 'bilibilis': 'B站',
    'douyin': '抖音', 'douyinie': '抖音', 'douyinshare': '抖音',
    'kuaishou': '快手', 'kuaishouie': '快手',
    'xiaohongshu': '小红书', 'xiaohongshuie': '小红书',
    'weibo': '微博', 'weiboie': '微博', 'weibovideo': '微博',
    'youtube': 'YouTube', 'youtubeie': 'YouTube',
    'twitter': 'X', 'twitterm': 'X', 'twitterbroadcast': 'X',
    'tiktok': 'TikTok', 'tiktokie': 'TikTok',
    'instagram': 'Instagram', 'instagramie': 'Instagram',
    'douyinmusic': '汽水音乐', 'soda': '汽水音乐', 'qishui': '汽水音乐',
    'ixigua': '西瓜视频', 'ixiguaie': '西瓜视频',
    'toutiao': '今日头条', 'jinri': '今日头条',
    'acfun': 'AcFun', 'acfunbangumi': 'AcFun',
    'pipixia': '皮皮虾', 'weixinchannels': '视频号', 'generic': '网页',
}


def _platform_names(raw):
    key = (raw or '').strip()
    low = key.lower()
    name = _PLATFORM_NAMES.get(low)
    if not name:
        for k, v in _PLATFORM_NAMES.items():
            if k in low:
                name = v
                break
    return key, (name or key or '网页')


def _clean_error(msg):
    s = str(msg or '')
    s = re.sub(r'\x1b\[[0-9;]*m', '', s)
    s = re.sub(r'^ERROR:\s*', '', s).strip()
    s = re.sub(r'^\[[^\]]+\]\s*', '', s)
    low = s.lower()
    if 'unsupported url' in low:
        return '这个链接暂时不支持，换一条试试'
    if 'requested format is not available' in low:
        return '没找到合适的清晰度，稍后再试'
    if 'sign in' in low or 'login' in low or 'cookies' in low or 'account' in low:
        return '这个视频需要登录才能下载，稍后再试'
    if 'private' in low:
        return '这是私密内容，下载不了'
    if 'not available in your country' in low or 'geo restrict' in low:
        return '这个视频有地区限制，当前网络下不了'
    if 'http error 404' in low:
        return '视频不存在或已被删除（404）'
    if 'http error 403' in low:
        return '网站拒绝了请求（403），稍后再试'
    if 'http error 412' in low:
        return '被网站的风控拦了一下（412），稍后再试'
    if 'timed out' in low or 'timeout' in low:
        return '网络超时了，检查一下网络再试'
    if ('unable to download webpage' in low or 'failed to resolve' in low
            or 'connection' in low or 'network' in low or 'urlopen error' in low):
        return '连不上这个网站，检查网络后再试'
    if 'incomplete read' in low or 'incompleteread' in low:
        return '下载中断了，点重试再下一遍'
    s = re.sub(r'\s+', ' ', s)
    return (s[:120] or '下载失败，请重试')


class _QuietLogger:
    def debug(self, msg):
        pass

    def warning(self, msg):
        pass

    def error(self, msg):
        pass


def _set(tid, **kw):
    with _LOCK:
        t = _TASKS.get(tid)
        if t is not None:
            t.update(kw)


def ytdlp_version():
    import yt_dlp
    return getattr(yt_dlp.version, '__version__', '') or ''


def parse_json(url):
    """解析一条链接；永远返回 JSON 字符串（ok / error）。"""
    try:
        info = parse(url)
        return json.dumps({'ok': True, **info}, ensure_ascii=False)
    except Exception as e:  # noqa: BLE001
        return json.dumps({'ok': False, 'error': _clean_error(e)}, ensure_ascii=False)


def parse(url):
    import yt_dlp
    opts = {
        'quiet': True,
        'no_warnings': True,
        'skip_download': True,
        'noplaylist': True,
        'socket_timeout': 20,
        'extract_flat': False,
        'logger': _QuietLogger(),
        'http_headers': {
            'User-Agent': ('Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 '
                           '(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36'),
        },
    }
    with yt_dlp.YoutubeDL(opts) as ydl:
        info = ydl.extract_info(url, download=False)
        info = ydl.sanitize_info(info) or {}

    part_count = 0
    if info.get('_type') == 'playlist':
        entries = [e for e in (info.get('entries') or []) if e]
        part_count = len(entries)
        if entries:
            info = entries[0]

    formats = info.get('formats') or []
    def _is_video(f):
        return (f.get('vcodec') or 'none') not in ('none', None) and (f.get('height') or 0) > 0
    def _is_audio_only(f):
        return (f.get('acodec') or 'none') not in ('none', None) and (f.get('vcodec') or 'none') in ('none', None)
    vids = [f for f in formats if _is_video(f)]
    auds = [f for f in formats if _is_audio_only(f)]
    best_v = max(vids, key=lambda f: (f.get('height') or 0, f.get('tbr') or 0, f.get('fps') or 0)) if vids else None
    best_a = max(auds, key=lambda f: (f.get('abr') or f.get('tbr') or 0)) if auds else None
    height = int((best_v or {}).get('height') or info.get('height') or 0)
    size = 0
    for f in (best_v, best_a):
        if f:
            size += int(f.get('filesize') or f.get('filesize_approx') or 0)
    if not size:
        size = int(info.get('filesize') or info.get('filesize_approx') or 0)
    quality = (str(height) + 'P') if height else (info.get('resolution') or '视频')
    pkey, pname = _platform_names(info.get('extractor_key') or info.get('extractor') or info.get('ie_key') or '')
    return {
        'title': (info.get('title') or '').strip() or '视频',
        'platform': pname,
        'platform_key': pkey,
        'uploader': info.get('uploader') or info.get('channel') or info.get('creator') or '',
        'duration': int(info.get('duration') or 0),
        'thumbnail': info.get('thumbnail') or '',
        'quality': quality,
        'height': height,
        'size': size,
        'ext': info.get('ext') or 'mp4',
        'id': str(info.get('id') or ''),
        'webpage_url': info.get('webpage_url') or url,
        'parts': part_count,
        'is_live': bool(info.get('is_live')),
    }


def start_download(task_id, url, options_json, out_dir, ffmpeg_path):
    """Kotlin 调用：起 Python 线程开始下载，立刻返回。"""
    try:
        options = json.loads(options_json or '{}')
    except Exception:  # noqa: BLE001
        options = {}
    os.makedirs(out_dir, exist_ok=True)
    with _LOCK:
        _TASKS[task_id] = {
            'state': 'queued', 'progress': 0.0, 'downloaded': 0, 'total': 0,
            'speed': 0.0, 'eta': 0, 'title': '', 'error': '', 'file': '', 'cancel': False,
        }
    t = threading.Thread(target=_run_download, args=(task_id, url, options, out_dir, ffmpeg_path), daemon=True)
    t.start()
    return task_id


def _run_download(task_id, url, options, out_dir, ffmpeg_path):
    import yt_dlp
    audio_only = bool(options.get('audio_only'))

    def hook(d):
        with _LOCK:
            st = _TASKS.get(task_id)
        if not st:
            raise yt_dlp.utils.DownloadCancelled('cancelled')
        if st.get('cancel'):
            raise yt_dlp.utils.DownloadCancelled('cancelled')
        status = d.get('status')
        if status == 'downloading':
            total = d.get('total_bytes') or d.get('total_bytes_estimate') or 0
            done = d.get('downloaded_bytes') or 0
            p = (done / total) if total else 0.0
            _set(task_id, state='downloading', downloaded=int(done), total=int(total or 0),
                 progress=min(max(p, 0.0), 0.999), speed=float(d.get('speed') or 0), eta=int(d.get('eta') or 0))
        elif status == 'finished':
            _set(task_id, state='processing', progress=0.999, speed=0.0, eta=0)

    ydl_opts = {
        'quiet': True,
        'no_warnings': True,
        'noprogress': True,
        'logger': _QuietLogger(),
        'outtmpl': os.path.join(out_dir, '%(title).80s [%(id)s].%(ext)s'),
        'restrictfilenames': False,
        'noplaylist': True,
        'continuedl': True,
        'retries': 5,
        'fragment_retries': 5,
        'socket_timeout': 30,
        'progress_hooks': [hook],
        'color': 'no_color',
    }
    if ffmpeg_path and os.path.exists(ffmpeg_path):
        ydl_opts['ffmpeg_location'] = ffmpeg_path
    if audio_only:
        ydl_opts['format'] = 'ba[ext=m4a]/ba/b[ext=m4a]/ba/b'
    else:
        ydl_opts['format'] = ('bv*[ext=mp4]+ba[ext=m4a]/bv*[ext=mp4]+ba/bv*+ba[ext=m4a]/bv*+ba/b')
        ydl_opts['merge_output_format'] = 'mp4'

    try:
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=True) or {}
        if info.get('_type') == 'playlist':
            info = next((e for e in (info.get('entries') or []) if e), {}) or {}
        title = info.get('title') or ''
        best = ''
        best_size = -1
        for name in os.listdir(out_dir):
            if name.endswith('.part') or name.endswith('.ytdl'):
                continue
            p = os.path.join(out_dir, name)
            if os.path.isfile(p):
                sz = os.path.getsize(p)
                if sz > best_size:
                    best, best_size = p, sz
        if not best:
            best = info.get('filepath') or ''
        if not best or not os.path.isfile(best):
            raise RuntimeError('没有找到下载好的文件')
        _set(task_id, state='done', progress=1.0, file=best, title=title,
             total=best_size, downloaded=best_size, speed=0.0, eta=0)
    except yt_dlp.utils.DownloadCancelled:
        _set(task_id, state='cancelled', speed=0.0)
    except Exception as e:  # noqa: BLE001
        with _LOCK:
            cancelled = bool((_TASKS.get(task_id) or {}).get('cancel'))
        if cancelled:
            _set(task_id, state='cancelled', speed=0.0)
        else:
            _set(task_id, state='error', error=_clean_error(e), speed=0.0)


def task_status(task_id):
    with _LOCK:
        st = _TASKS.get(task_id)
        if st is None:
            return json.dumps({'state': 'missing'})
        out = {k: v for k, v in st.items() if k != 'cancel'}
    return json.dumps(out, ensure_ascii=False)


def cancel(task_id):
    with _LOCK:
        st = _TASKS.get(task_id)
        if st is not None:
            st['cancel'] = True
    return True


def cleanup(task_id):
    with _LOCK:
        _TASKS.pop(task_id, None)
    return True


def export_audio(src, dst, ffmpeg_path):
    """从视频/音频文件里原样取出音轨（不重新编码）：FFmpeg `-vn -c:a copy`。
    AAC → .m4a（-f ipod），MP3 → .mp3（-f mp3）。成功返回 True。"""
    import subprocess
    try:
        if not src or not dst or not ffmpeg_path or not os.path.isfile(src) or not os.path.exists(ffmpeg_path):
            return False
        cmd = [ffmpeg_path, '-y', '-hide_banner', '-loglevel', 'error', '-i', src, '-vn', '-c:a', 'copy']
        low = dst.lower()
        if low.endswith('.m4a'):
            cmd += ['-movflags', '+faststart', '-f', 'ipod']
        elif low.endswith('.mp3'):
            cmd += ['-f', 'mp3']
        cmd += [dst]
        r = subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=300)
        return r.returncode == 0 and os.path.isfile(dst) and os.path.getsize(dst) > 0
    except Exception:  # noqa: BLE001
        return False
