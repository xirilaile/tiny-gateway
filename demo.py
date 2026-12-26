from http.server import BaseHTTPRequestHandler, HTTPServer


class Echo(BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.end_headers()
        self.wfile.write(self.path.encode())


if __name__ == '__main__':
    HTTPServer(('127.0.0.1', 9010), Echo).serve_forever()
