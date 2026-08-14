import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class RajamaniMart {

    public static class User {
        private Long id;
        private String username;
        private String email;
        private String password;
        private String role;

        public User(Long id, String username, String email, String password, String role) {
            this.id = id;
            this.username = username;
            this.email = email;
            this.password = password;
            this.role = role;
        }

        public Long getId() { return id; }
        public String getUsername() { return username; }
        public String getEmail() { return email; }
        public String getPassword() { return password; }
        public String getRole() { return role; }
    }

    private static final Map<String, User> userDatabase = new ConcurrentHashMap<>();
    private static final Map<String, User> activeSessions = new ConcurrentHashMap<>();
    private static final AtomicLong idGenerator = new AtomicLong(1);

    public static void main(String[] args) throws IOException {
        User admin = new User(idGenerator.getAndIncrement(), "admin", "admin@mart.com", "admin123", "ADMIN");
        userDatabase.put(admin.getEmail(), admin);

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        server.createContext("/", new IndexHandler());
        server.createContext("/api/auth/register", new RegisterHandler());
        server.createContext("/api/auth/login", new LoginHandler());
        server.createContext("/api/dashboard", new AuthFilter(new DashboardHandler()));

        server.setExecutor(null);
        System.out.println("Server running at http://localhost:8080/");
        server.start();
    }

    static class AuthFilter implements HttpHandler {
        private final HttpHandler nextHandler;

        public AuthFilter(HttpHandler nextHandler) {
            this.nextHandler = nextHandler;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");
            String sessionId = getSessionIdFromCookie(cookieHeader);

            if (sessionId != null && activeSessions.containsKey(sessionId)) {
                nextHandler.handle(exchange);
            } else {
                String response = "{\"message\":\"Unauthorized. Please login first.\"}";
                sendJsonResponse(exchange, 401, response);
            }
        }

        private String getSessionIdFromCookie(String cookieHeader) {
            if (cookieHeader == null) return null;
            for (String cookie : cookieHeader.split(";")) {
                String[] pair = cookie.trim().split("=");
                if (pair.length == 2 && "SESSIONID".equals(pair[0])) {
                    return pair[1];
                }
            }
            return null;
        }
    }

    static class RegisterHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"message\":\"Method Not Allowed\"}");
                return;
            }

            Map<String, String> body = parseFormData(readRequestBody(exchange));
            String username = body.get("username");
            String email = body.get("email");
            String password = body.get("password");
            String role = body.get("role");

            if (userDatabase.containsKey(email)) {
                sendJsonResponse(exchange, 400, "{\"message\":\"Email already registered!\"}");
                return;
            }

            if ("ADMIN".equalsIgnoreCase(role)) {
                sendJsonResponse(exchange, 403, "{\"message\":\"Cannot register as ADMIN directly!\"}");
                return;
            }

            User newUser = new User(idGenerator.getAndIncrement(), username, email, password, role);
            userDatabase.put(email, newUser);

            sendJsonResponse(exchange, 201, "{\"message\":\"Registration successful! Please login.\"}");
        }
    }

    static class LoginHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 405, "{\"message\":\"Method Not Allowed\"}");
                return;
            }

            Map<String, String> body = parseFormData(readRequestBody(exchange));
            String email = body.get("email");
            String password = body.get("password");

            User user = userDatabase.get(email);

            if (user == null || !user.getPassword().equals(password)) {
                sendJsonResponse(exchange, 401, "{\"message\":\"Invalid email or password!\"}");
                return;
            }

            String sessionId = UUID.randomUUID().toString();
            activeSessions.put(sessionId, user);

            exchange.getResponseHeaders().add("Set-Cookie", "SESSIONID=" + sessionId + "; Path=/; HttpOnly");

            String response = String.format("{\"message\":\"Login successful!\",\"username\":\"%s\",\"role\":\"%s\"}",
                    user.getUsername(), user.getRole());
            sendJsonResponse(exchange, 200, response);
        }
    }

    static class DashboardHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            sendJsonResponse(exchange, 200, "{\"message\":\"Welcome to your dashboard!\"}");
        }
    }

    static class IndexHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Login & Register - Week 1</title>
                    <style>
                        body { font-family: Arial, sans-serif; background: #f4f4f9; padding: 50px; }
                        .card { max-width: 350px; margin: auto; background: white; padding: 25px; border-radius: 8px; box-shadow: 0 0 10px rgba(0,0,0,0.1); }
                        .form-group { margin-bottom: 12px; }
                        label { display: block; margin-bottom: 4px; font-weight: bold; font-size: 14px; }
                        input, select, button { display: block; width: 100%; padding: 10px; box-sizing: border-box; border: 1px solid #ccc; border-radius: 4px; font-size: 14px; }
                        input:focus, select:focus { border-color: #007bff; outline: none; }
                        button { background: #28a745; color: white; border: none; cursor: pointer; margin-top: 10px; font-weight: bold; }
                        button:hover { background: #218838; }
                        button.alt { background: #007bff; margin-top: 8px; }
                        button.alt:hover { background: #0069d9; }
                    </style>
                </head>
                <body>
                    <div class="card" id="loginCard">
                        <h2>Login</h2>
                        <div class="form-group">
                            <label for="lEmail">Email Address</label>
                            <input type="email" id="lEmail" placeholder="Enter email" name="email" autocomplete="email">
                        </div>
                        <div class="form-group">
                            <label for="lPassword">Password</label>
                            <input type="password" id="lPassword" placeholder="Enter password" name="password">
                        </div>
                        <button type="button" onclick="login()">Login</button>
                        <button type="button" class="alt" onclick="toggle()">Switch to Register</button>
                    </div>

                    <div class="card" id="regCard" style="display:none;">
                        <h2>Register</h2>
                        <div class="form-group">
                            <label for="rUser">Username</label>
                            <input type="text" id="rUser" placeholder="Enter username" name="username">
                        </div>
                        <div class="form-group">
                            <label for="rEmail">Email Address</label>
                            <input type="email" id="rEmail" placeholder="Enter email" name="email" autocomplete="email">
                        </div>
                        <div class="form-group">
                            <label for="rPassword">Password</label>
                            <input type="password" id="rPassword" placeholder="Enter password" name="password">
                        </div>
                        <div class="form-group">
                            <label for="rRole">Select Role</label>
                            <select id="rRole">
                                <option value="BUYER">Buyer</option>
                                <option value="SELLER">Seller</option>
                            </select>
                        </div>
                        <button type="button" onclick="register()">Register</button>
                        <button type="button" class="alt" onclick="toggle()">Switch to Login</button>
                    </div>

                    <script>
                        function toggle() {
                            let l = document.getElementById('loginCard');
                            let r = document.getElementById('regCard');
                            l.style.display = l.style.display === 'none' ? 'block' : 'none';
                            r.style.display = r.style.display === 'none' ? 'block' : 'none';
                        }

                        async function register() {
                            let u = document.getElementById('rUser').value;
                            let e = document.getElementById('rEmail').value;
                            let p = document.getElementById('rPassword').value;
                            let r = document.getElementById('rRole').value;
                            let body = `username=${encodeURIComponent(u)}&email=${encodeURIComponent(e)}&password=${encodeURIComponent(p)}&role=${encodeURIComponent(r)}`;
                            let res = await fetch('/api/auth/register', { 
                                method: 'POST', 
                                headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                                body: body 
                            });
                            let data = await res.json();
                            alert(data.message);
                            if(res.ok) toggle();
                        }

                        async function login() {
                            let e = document.getElementById('lEmail').value;
                            let p = document.getElementById('lPassword').value;
                            let body = `email=${encodeURIComponent(e)}&password=${encodeURIComponent(p)}`;
                            let res = await fetch('/api/auth/login', { 
                                method: 'POST', 
                                headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                                body: body 
                            });
                            let data = await res.json();
                            alert(data.message);
                        }
                    </script>
                </body>
                </html>
                """;

            exchange.getResponseHeaders().set("Content-Type", "text/html");
            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        InputStream is = exchange.getRequestBody();
        return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseFormData(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isEmpty()) return map;
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=");
            if (kv.length == 2) {
                map.put(java.net.URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                        java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    private static void sendJsonResponse(HttpExchange exchange, int statusCode, String responseJson) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}