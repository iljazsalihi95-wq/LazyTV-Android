#!/usr/bin/env python3
"""Read-only bounded provider diagnostics. Never print URLs or credentials."""
import concurrent.futures
import json
from pathlib import Path
import urllib.error
import urllib.parse
import urllib.request

CATALOG = json.loads((Path(__file__).resolve().parents[1] / 'app/src/main/assets/lazytv_managed_backend.json').read_text())['catalog_url']
HEADERS = {'User-Agent': 'Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36', 'Accept': '*/*'}


def probe(server):
    report = {'server': server}
    try:
        url = CATALOG + '?' + urllib.parse.urlencode({'action': 'channels', 'server': server})
        with urllib.request.urlopen(url, timeout=30) as response:
            data = json.load(response)
        rows = [r for r in data.get('channels', []) if r.get('active', True)]
        report.update(ok=data.get('ok', False), channels=len(rows), samples=[])
        for sample_index, row in enumerate(rows[:2]):
            sample = {}
            try:
                url = row.get('url', '')
                if not url.startswith(('http://', 'https://')):
                    sample['result'] = 'non-http-command'
                else:
                    request = urllib.request.Request(url, headers=HEADERS)
                    with urllib.request.urlopen(request, timeout=10) as response:
                        chunk = response.read(512)
                        sample.update(status=response.status, bytes=len(chunk), content_type=response.headers.get_content_type(), manifest=chunk.lstrip().startswith(b'#EXTM3U'))
            except urllib.error.HTTPError as error:
                sample['status'] = error.code
                # If this is an ordinary Xtream URL, check the same stored account.
                # Emit authorization state only, never identity or request details.
                if error.code == 511:
                    if sample_index == 0:
                        sample['client_checks'] = []
                        for agent in ['IPTVSmartersPro', 'VLC/3.0.21 LibVLC/3.0.21']:
                            client = {'client': agent}
                            try:
                                headers = dict(HEADERS, **{'User-Agent': agent})
                                with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=10) as response:
                                    client.update(status=response.status, bytes=len(response.read(188)))
                            except urllib.error.HTTPError as client_error:
                                client['status'] = client_error.code
                            except Exception as client_error:
                                client['error_type'] = type(client_error).__name__
                            sample['client_checks'].append(client)
                    parsed = urllib.parse.urlsplit(url)
                    parts = parsed.path.strip('/').split('/')
                    if len(parts) >= 4 and parts[0] == 'live':
                        try:
                            query = urllib.parse.urlencode({'username': urllib.parse.unquote(parts[1]), 'password': urllib.parse.unquote(parts[2])})
                            account_url = urllib.parse.urlunsplit((parsed.scheme, parsed.netloc, '/player_api.php', query, ''))
                            with urllib.request.urlopen(urllib.request.Request(account_url, headers=HEADERS), timeout=10) as response:
                                account = json.load(response).get('user_info', {})
                            sample['account_auth'] = str(account.get('auth', 'unknown'))
                            state = str(account.get('status', 'unknown'))
                            sample['account_status'] = state if state.lower() in ('active', 'expired', 'disabled', 'banned') else 'unknown'
                        except Exception as account_error:
                            sample['account_check_error_type'] = type(account_error).__name__
            except Exception as error:
                sample['error_type'] = type(error).__name__
            report['samples'].append(sample)
    except Exception as error:
        report['error_type'] = type(error).__name__
    return report


if __name__ == '__main__':
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        for report in pool.map(probe, ['MASTER', 'LAZI IPTV', 'Krystal']):
            print(json.dumps(report), flush=True)
    print('Catalog/HTTP diagnostics only; not decoder or physical Fire TV validation.')
