import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class EchoBackend {
    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 9000;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> {
            StringBuilder sb = new StringBuilder();
            sb.append(exchange.getRequestMethod()).append(' ').append(exchange.getRequestURI()).append('\n');
            exchange.getRequestHeaders().forEach((name, values) ->
                    sb.append(name).append(": ").append(String.join(",", values)).append('\n'));
            byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        System.out.println("Echo backend listening on http://localhost:" + port);
    }
}
