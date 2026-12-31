"""A stand-in for Google Images for the emulator smoke test, so the emulator never searches Google.

Serves /images?q=... (a page with the search words and one big picture) and /picture.jpg (tools/smoke-picture.jpg,
1600x1200 with a made-up GPS position). Run on the CI host: python3 -I tools/fake_image_search.py 8093; the emulator
reaches it at 10.0.2.2. Prints each request, so steps.txt can show what the app asked for.
"""
import html, os, sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

PICTURE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'smoke-picture.jpg')


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlparse(self.path)
        print('GET', self.path, flush=True)
        if url.path == '/images':
            q = html.escape(parse_qs(url.query).get('q', [''])[0])
            body = (f'<!doctype html><html><head><meta name="viewport" content="width=device-width">'
                    f'<title>{q}</title></head><body style="margin:12px;font-family:sans-serif">'
                    f'<p>Pictures of {q}</p><img src="/picture.jpg" alt="{q}" style="width:100%"></body></html>').encode()
            self.send(200, 'text/html; charset=utf-8', body)
        elif url.path == '/picture.jpg':
            with open(PICTURE, 'rb') as f:
                self.send(200, 'image/jpeg', f.read())
        else:
            self.send(404, 'text/plain', b'not here')

    def send(self, code, kind, body):
        self.send_response(code)
        self.send_header('Content-Type', kind)
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


if __name__ == '__main__':
    ThreadingHTTPServer(('0.0.0.0', int(sys.argv[1]) if len(sys.argv) > 1 else 8093), Handler).serve_forever()
