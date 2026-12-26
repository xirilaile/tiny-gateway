import com.sun.net.httpserver.*;
import java.net.*;
import java.io.*;
import java.util.Scanner;

public class GatewayTest {
    static void check(int port, String path, int expected, String body) throws Exception {
        URL url = new URL("http://127.0.0.1:" + port + path);
        HttpURLConnection c = (HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
        c.setReadTimeout(5000);
        try {
            if (c.getResponseCode() != expected) throw new AssertionError(path);
            if (body != null) try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) {
                if (!body.equals(s.nextLine())) throw new AssertionError("body mismatch");
            }
        } finally { c.disconnect(); }
    }

    public static void main(String[] a) throws Exception {
        HttpServer backend = HttpServer.create(new InetSocketAddress("127.0.0.1",0), 0);
        backend.createContext("/ping", x -> Gateway.send(x,200,Gateway.bytes(x.getRequestURI().toString())));
        backend.createContext("/redirect", x -> Gateway.send(x,302,new byte[0]));
        backend.start();
        HttpServer gateway = Gateway.start(0, backend.getAddress().getPort(), 2, null);
        try {
            int port = gateway.getAddress().getPort();
            check(port,"/health",200,"ok");
            check(port,"/api/../hidden",404,null);
            check(port,"/api/ping?q=1",200,"/ping?q=1");
            check(port,"/api/redirect",502,null);
            check(port,"/api/ping",429,null);
            System.out.println("Gateway OK");
        } finally { gateway.stop(0); backend.stop(0); }
    }
}
