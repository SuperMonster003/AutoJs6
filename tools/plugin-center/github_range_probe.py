"""Probes how a GitHub release asset answers the requests of the plugin package store (plugin-center P1, T3 / D13).

Usage: py -3.12 -I -u tools/plugin-center/github_range_probe.py URL [--offset N]

URL is a `browser_download_url` of a release asset. The redirect is followed by hand so every hop is reported, then the
final (signed) location is asked:
  1 GET Range: bytes=N-                      status, Accept-Ranges, Content-Range, Content-Length, ETag, Last-Modified
  2 GET Range + If-Range: <ETag>             206 expected when the ETag is a strong validator
  3 GET Range + If-Range: "not-the-etag"     200 expected (the whole entity)
  4 GET Range + If-Range: <Last-Modified>    whether a date validator is honoured
  5 GET If-None-Match: <ETag>                304 expected; 5b with another ETag: 200 expected
  4b / 4c GET If-Modified-Since              304 for the Last-Modified, 200 for an old date
  6 a second redirect: whether the ETag and Last-Modified of a new signed location are the same
Bodies are read only as far as needed (at most 64 KiB) and counted, never printed.

zh-CN: 探测 GitHub 发布资产对安装包仓库请求 (续传 Range / If-Range, 条件请求) 的实际应答, 输出每步的状态码与验证头.
"""
import argparse
import http.client
import json
import sys
import urllib.parse

UA = 'AutoJs6-plugin-center-range-probe'
READ_LIMIT = 64 * 1024


def request(url, headers):
    parts = urllib.parse.urlsplit(url)
    conn_cls = http.client.HTTPSConnection if parts.scheme == 'https' else http.client.HTTPConnection
    conn = conn_cls(parts.netloc, timeout=30)
    path = parts.path + ('?' + parts.query if parts.query else '')
    conn.request('GET', path, headers={'User-Agent': UA, 'Accept-Encoding': 'identity', **headers})
    response = conn.getresponse()
    body = response.read(READ_LIMIT)
    result = {
        'status': response.status,
        'host': parts.hostname,
        'accept_ranges': response.getheader('Accept-Ranges'),
        'content_range': response.getheader('Content-Range'),
        'content_length': response.getheader('Content-Length'),
        'etag': response.getheader('ETag'),
        'last_modified': response.getheader('Last-Modified'),
        'location': response.getheader('Location'),
        'body_bytes_read': len(body),
    }
    conn.close()
    return result


def resolve(url):
    hops = []
    current = url
    for _ in range(5):
        answer = request(current, {})
        hops.append({'status': answer['status'], 'host': answer['host']})
        if answer['status'] in (301, 302, 303, 307, 308) and answer['location']:
            current = urllib.parse.urljoin(current, answer['location'])
            continue
        return current, hops
    sys.exit('too many redirects')


def strong(etag):
    return bool(etag) and not etag.startswith('W/')


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('url')
    parser.add_argument('--offset', type=int, default=100000)
    args = parser.parse_args()
    rng = {'Range': 'bytes=%d-' % args.offset}

    final, hops = resolve(args.url)
    print('redirects: %s' % ' -> '.join('%s %s' % (h['status'], h['host']) for h in hops))
    first = request(final, rng)
    print('1 range: %s' % json.dumps({k: first[k] for k in ('status', 'accept_ranges', 'content_range', 'content_length', 'etag', 'last_modified')}))
    etag, modified = first['etag'], first['last_modified']
    print('  etag strong=%s' % strong(etag))
    if etag:
        second = request(final, {**rng, 'If-Range': etag})
        print('2 if-range etag: status=%s content_range=%s' % (second['status'], second['content_range']))
        third = request(final, {**rng, 'If-Range': '"not-the-etag"'})
        print('3 if-range other etag: status=%s content_length=%s' % (third['status'], third['content_length']))
        fifth = request(final, {'If-None-Match': etag})
        print('5 if-none-match: status=%s' % fifth['status'])
        other = request(final, {'If-None-Match': '"not-the-etag"'})
        print('5b if-none-match other etag: status=%s etag=%s' % (other['status'], other['etag']))
    if modified:
        fourth = request(final, {**rng, 'If-Range': modified})
        print('4 if-range last-modified: status=%s content_range=%s' % (fourth['status'], fourth['content_range']))
        since = request(final, {'If-Modified-Since': modified})
        print('4b if-modified-since: status=%s' % since['status'])
        older = request(final, {'If-Modified-Since': 'Thu, 01 Jan 2015 00:00:00 GMT'})
        print('4c if-modified-since 2015: status=%s' % older['status'])
    again, _ = resolve(args.url)
    sixth = request(again, rng)
    print('6 new signed location: same_location=%s same_etag=%s same_last_modified=%s' % (
        again == final, sixth['etag'] == etag, sixth['last_modified'] == modified))
    # The redirect of a fresh request: does the original URL itself answer ranges (no redirect followed by a client)?
    # zh-CN: 原始地址本身 (不跟随重定向) 对 Range 的应答.
    direct = request(args.url, rng)
    print('7 original url with range (redirect not followed): status=%s' % direct['status'])
    return 0


if __name__ == '__main__':
    sys.exit(main())
