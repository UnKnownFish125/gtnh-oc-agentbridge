package com.agentbridge.http;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import com.agentbridge.AgentBridge;
import com.agentbridge.CardRegistry;
import com.agentbridge.MachineControl;
import com.agentbridge.ServerTasks;
import com.agentbridge.TerminalFinder;
import com.agentbridge.oc.AgentCardEnvironment;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import li.cil.oc.api.internal.TextBuffer;

/**
 * Minimal local HTTP JSON bridge exposed to external agents.
 *
 * Security: binds to 127.0.0.1 by default; every request needs the configured token.
 */
public final class BridgeHttpServer {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping()
        .create();

    private static volatile ServerSocket serverSocket;
    private static volatile Thread acceptThread;

    private BridgeHttpServer() {}

    public static synchronized void start() {
        if (serverSocket != null) {
            return;
        }
        try {
            InetAddress address = InetAddress.getByName(AgentBridge.bind);
            ServerSocket socket = new ServerSocket();
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(address, AgentBridge.port));
            serverSocket = socket;
            acceptThread = new Thread(BridgeHttpServer::acceptLoop, "agentbridge-http");
            acceptThread.setDaemon(true);
            acceptThread.start();
            AgentBridge.LOG.info("Agent bridge HTTP server listening on {}:{}", AgentBridge.bind, AgentBridge.port);
        } catch (Throwable t) {
            AgentBridge.LOG.error("Failed to start agent bridge HTTP server", t);
        }
    }

    public static synchronized void stop() {
        ServerSocket socket = serverSocket;
        serverSocket = null;
        if (socket != null) {
            try {
                socket.close();
            } catch (Throwable ignored) {
                // closing
            }
            AgentBridge.LOG.info("Agent bridge HTTP server stopped");
        }
    }

    private static void acceptLoop() {
        while (true) {
            ServerSocket socket = serverSocket;
            if (socket == null || socket.isClosed()) {
                return;
            }
            try {
                final Socket client = socket.accept();
                Thread worker = new Thread(() -> handle(client), "agentbridge-conn");
                worker.setDaemon(true);
                worker.start();
            } catch (Throwable t) {
                ServerSocket current = serverSocket;
                if (current == null || current.isClosed()) {
                    return;
                }
            }
        }
    }

    private static void handle(Socket client) {
        try {
            client.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();
            Request request = Request.read(in);
            if (request == null) {
                return;
            }
            Response response = route(request);
            send(out, response.code, response.body);
        } catch (Throwable t) {
            AgentBridge.LOG.warn("Agent bridge request failed", t);
        } finally {
            try {
                client.close();
            } catch (Throwable ignored) {
                // closing
            }
        }
    }

    private static Response route(Request request) {
        boolean globalAuth = isAuthorized(request);
        if ("/".equals(request.path) || "/help".equals(request.path)) {
            if (!globalAuth) {
                return json(401, error("unauthorized", "missing or invalid token"));
            }
            JsonObject info = new JsonObject();
            info.addProperty("name", AgentBridge.NAME);
            info.addProperty("version", AgentBridge.VERSION);
            info.addProperty("cards", CardRegistry.all()
                .size());
            JsonArray endpoints = new JsonArray();
            endpoints.add(new com.google.gson.JsonPrimitive("GET /cards"));
            endpoints.add(new com.google.gson.JsonPrimitive("GET /cards/<id>"));
            endpoints.add(new com.google.gson.JsonPrimitive("POST /cards/<id>/reboot"));
            endpoints.add(new com.google.gson.JsonPrimitive("POST /cards/<id>/shutdown"));
            endpoints.add(new com.google.gson.JsonPrimitive("POST /cards/<id>/poweron"));
            endpoints.add(new com.google.gson.JsonPrimitive("GET /cards/<id>/screen"));
            endpoints.add(new com.google.gson.JsonPrimitive("POST /cards/<id>/paste {\"text\":\"...\"}"));
            endpoints.add(new com.google.gson.JsonPrimitive("POST /cards/<id>/type {\"text\":\"...\"}"));
            endpoints.add(new com.google.gson.JsonPrimitive("POST /cards/<id>/keys {\"keys\":[{\"char\":\"a\",\"code\":0,\"down\":true}]}"));
            info.add("endpoints", endpoints);
            return json(200, info);
        }
        String[] parts = pathParts(request.path);
        if (parts.length < 1 || !"cards".equals(parts[0])) {
            return json(404, error("not_found", request.path));
        }
        if (parts.length == 1) {
            if (!globalAuth) {
                return json(401, error("unauthorized", "missing or invalid token"));
            }
            return json(200, listCards());
        }
        AgentCardEnvironment env = CardRegistry.find(parts[1]);
        if (env == null) {
            return json(404, error("unknown_card", parts[1]));
        }
        if (!globalAuth && !isCardAuthorized(request, env)) {
            return json(401, error("unauthorized", "missing or invalid card token"));
        }
        if (parts.length == 2) {
            return json(200, status(env));
        }
        String action = parts[2];
        try {
            switch (action) {
                case "status":
                    return json(200, status(env));
                case "reboot": {
                    if (!"POST".equals(request.method)) return json(405, error("method", "POST required"));
                    final AgentCardEnvironment target = env;
                    ServerTasks.callOnServer(new Callable<Boolean>() {

                        @Override
                        public Boolean call() {
                            MachineControl.reboot(target.getHost(), 20);
                            return Boolean.TRUE;
                        }
                    }, 8000);
                    return json(200, ok("reboot scheduled"));
                }
                case "shutdown": {
                    if (!"POST".equals(request.method)) return json(405, error("method", "POST required"));
                    final AgentCardEnvironment target = env;
                    Boolean changed = ServerTasks.callOnServer(new Callable<Boolean>() {

                        @Override
                        public Boolean call() {
                            return MachineControl.stop(target.getHost());
                        }
                    }, 8000);
                    return json(200, ok("shutdown " + changed));
                }
                case "poweron": {
                    if (!"POST".equals(request.method)) return json(405, error("method", "POST required"));
                    final AgentCardEnvironment target = env;
                    Boolean changed = ServerTasks.callOnServer(new Callable<Boolean>() {

                        @Override
                        public Boolean call() {
                            return MachineControl.start(target.getHost());
                        }
                    }, 8000);
                    return json(200, ok("poweron " + changed));
                }
                case "screen":
                    return json(200, screen(env));
                case "paste": {
                    if (!"POST".equals(request.method)) return json(405, error("method", "POST required"));
                    String text = jsonText(bodyText(request));
                    return json(200, paste(env, text));
                }
                case "type": {
                    if (!"POST".equals(request.method)) return json(405, error("method", "POST required"));
                    String text = jsonText(bodyText(request));
                    return json(200, type(env, text));
                }
                case "keys": {
                    if (!"POST".equals(request.method)) return json(405, error("method", "POST required"));
                    return json(200, keys(env, request));
                }
                default:
                    return json(404, error("unknown_action", action));
            }
        } catch (Throwable t) {
            AgentBridge.LOG.warn("Agent bridge action failed: " + action, t);
            return json(500, error("internal", t.getClass()
                .getSimpleName() + ": " + t.getMessage()));
        }
    }

    private static JsonObject listCards() {
        JsonArray cards = new JsonArray();
        for (AgentCardEnvironment env : CardRegistry.all()) {
            cards.add(status(env));
        }
        JsonObject result = new JsonObject();
        result.add("cards", cards);
        return result;
    }

    private static JsonObject status(final AgentCardEnvironment env) {
        try {
            return ServerTasks.callOnServer(new Callable<JsonObject>() {

                @Override
                public JsonObject call() {
                    return buildStatus(env);
                }
            }, 8000);
        } catch (Throwable t) {
            AgentBridge.LOG.warn("Failed to build card status", t);
            JsonObject json = new JsonObject();
            json.addProperty("id", env.getCardId());
            json.addProperty("error", "status_failed");
            return json;
        }
    }

    private static JsonObject buildStatus(AgentCardEnvironment env) {
        JsonObject json = new JsonObject();
        json.addProperty("id", env.getCardId());
        json.addProperty("token", env.getCardToken());
        json.addProperty("hostType", env.getHostType());
        try {
            int dim = env.getHost()
                .world().provider.dimensionId;
            json.addProperty("dimension", dim);
            json.addProperty(
                "x",
                (int) Math.floor(
                    env.getHost()
                        .xPosition()));
            json.addProperty(
                "y",
                (int) Math.floor(
                    env.getHost()
                        .yPosition()));
            json.addProperty(
                "z",
                (int) Math.floor(
                    env.getHost()
                        .zPosition()));
        } catch (Throwable ignored) {
            // host not in world
        }
        json.add("machine", MachineControl.status(env.getHost()));
        TextBuffer buffer = TerminalFinder.find(env.getHost());
        json.addProperty(
            "terminal",
            buffer == null ? null
                : buffer.getClass()
                    .getName());
        return json;
    }

    private static JsonObject screen(final AgentCardEnvironment env) throws Exception {
        return ServerTasks.callOnServer(new Callable<JsonObject>() {

            @Override
            public JsonObject call() {
                TextBuffer buffer = TerminalFinder.find(env.getHost());
                JsonObject json = new JsonObject();
                if (buffer == null) {
                    json.addProperty("error", "no_terminal");
                    json.addProperty("probe", TerminalFinder.describe(env.getHost()));
                    return json;
                }
                int width = buffer.getWidth();
                int height = buffer.getHeight();
                json.addProperty("width", width);
                json.addProperty("height", height);
                json.addProperty(
                    "buffer",
                    buffer.getClass()
                        .getName());
                JsonArray lines = new JsonArray();
                for (int y = 0; y < height; y++) {
                    StringBuilder line = new StringBuilder(width);
                    for (int x = 0; x < width; x++) {
                        char c = buffer.get(x, y);
                        line.append(c == 0 ? ' ' : c);
                    }
                    String text = line.toString();
                    int end = text.length();
                    while (end > 0 && text.charAt(end - 1) == ' ') {
                        end--;
                    }
                    lines.add(new com.google.gson.JsonPrimitive(text.substring(0, end)));
                }
                json.add("lines", lines);
                return json;
            }
        }, 8000);
    }

    private static JsonObject paste(final AgentCardEnvironment env, final String text) throws Exception {
        return ServerTasks.callOnServer(new Callable<JsonObject>() {

            @Override
            public JsonObject call() {
                TextBuffer buffer = TerminalFinder.find(env.getHost());
                if (buffer == null) {
                    return error("no_terminal", TerminalFinder.describe(env.getHost()));
                }
                MachineControl.typeText(env.getHost(), text);
                MachineControl.typeText(env.getHost(), "\n");
                JsonObject json = ok("pasted");
                json.addProperty("length", text.length());
                return json;
            }
        }, 8000);
    }

    private static JsonObject type(final AgentCardEnvironment env, final String text) throws Exception {
        return ServerTasks.callOnServer(new Callable<JsonObject>() {

            @Override
            public JsonObject call() {
                TextBuffer buffer = TerminalFinder.find(env.getHost());
                if (buffer == null) {
                    return error("no_terminal", TerminalFinder.describe(env.getHost()));
                }
                MachineControl.typeText(env.getHost(), text);
                JsonObject json = ok("typed");
                json.addProperty("length", text.length());
                return json;
            }
        }, 15000);
    }

    private static JsonObject keys(final AgentCardEnvironment env, Request request) throws Exception {
        final JsonArray keys;
        try {
            JsonElement parsed = new JsonParser().parse(request.bodyText());
            keys = parsed.getAsJsonObject()
                .getAsJsonArray("keys");
        } catch (Throwable t) {
            return error("bad_json", "expected {\"keys\":[...]}");
        }
        return ServerTasks.callOnServer(new Callable<JsonObject>() {

            @Override
            public JsonObject call() {
                TextBuffer buffer = TerminalFinder.find(env.getHost());
                if (buffer == null) {
                    return error("no_terminal", TerminalFinder.describe(env.getHost()));
                }
                boolean ctrlHeld = false;
                boolean shiftHeld = false;
                boolean altHeld = false;
                int count = 0;
                for (JsonElement element : keys) {
                    JsonObject key = element.getAsJsonObject();
                    String text = key.has("char") ? key.get("char")
                        .getAsString() : "";
                    boolean down = !key.has("down") || key.get("down")
                        .getAsBoolean();
                    int code = key.has("code") ? key.get("code")
                        .getAsInt() : -1;

                    // Multi-character payload: type each character as its own key_down/key_up pair.
                    if (text.length() > 1) {
                        for (int i = 0; i < text.length(); i++) {
                            char typed = text.charAt(i);
                            int typedCode = code >= 0 ? code : MachineControl.keyCode(typed);
                            MachineControl.sendKey(env.getHost(), typed, typedCode, true);
                            MachineControl.sendKey(env.getHost(), typed, typedCode, false);
                            count += 2;
                        }
                        continue;
                    }

                    char c = text.isEmpty() ? '\u0000' : text.charAt(0);
                    if (code < 0) {
                        code = MachineControl.keyCode(c);
                    }
                    // Track explicit modifier presses so auto-modifier handling does not repeat them.
                    if (code == 29) {
                        ctrlHeld = down;
                    } else if (code == 42) {
                        shiftHeld = down;
                    } else if (code == 56) {
                        altHeld = down;
                    }

                    boolean autoCtrl = wants(key, "ctrl") && !ctrlHeld;
                    boolean autoShift = wants(key, "shift") && !shiftHeld;
                    boolean autoAlt = wants(key, "alt") && !altHeld;
                    if (autoCtrl) {
                        MachineControl.sendKey(env.getHost(), '\u0000', 29, true);
                    }
                    if (autoShift) {
                        MachineControl.sendKey(env.getHost(), '\u0000', 42, true);
                    }
                    if (autoAlt) {
                        MachineControl.sendKey(env.getHost(), '\u0000', 56, true);
                    }

                    MachineControl.sendKey(env.getHost(), c, code, down);

                    if (autoAlt) {
                        MachineControl.sendKey(env.getHost(), '\u0000', 56, false);
                    }
                    if (autoShift) {
                        MachineControl.sendKey(env.getHost(), '\u0000', 42, false);
                    }
                    if (autoCtrl) {
                        MachineControl.sendKey(env.getHost(), '\u0000', 29, false);
                    }
                    count++;
                }
                JsonObject json = ok("keys sent");
                json.addProperty("count", count);
                return json;
            }
        }, 15000);
    }

    private static boolean wants(JsonObject key, String name) {
        return key.has(name) && key.get(name)
            .getAsBoolean();
    }

    private static int keyCode(char c) {
        if (c == '\n' || c == '\r') {
            return 28;
        }
        if (c == '\b') {
            return 14;
        }
        if (c == '\t') {
            return 15;
        }
        if (c == 27) {
            return 1;
        }
        return 0;
    }

    private static String bodyText(Request request) {
        return request.bodyText();
    }

    /** Accept either {"text":"..."} or a raw text body. */
    private static String jsonText(String body) {
        if (body == null) {
            return "";
        }
        String trimmed = body.trim();
        if (!trimmed.startsWith("{")) {
            return body;
        }
        try {
            JsonObject object = new JsonParser().parse(trimmed)
                .getAsJsonObject();
            if (object.has("text")) {
                return object.get("text")
                    .getAsString();
            }
        } catch (Throwable ignored) {
            // fall through to raw text
        }
        return body;
    }

    private static boolean isCardAuthorized(Request request, AgentCardEnvironment env) {
        String token = env.getCardToken();
        if (token == null || token.isEmpty()) {
            return false;
        }
        String auth = request.headers.get("authorization");
        if (auth != null && auth.equals("Bearer " + token)) {
            return true;
        }
        if (token.equals(request.headers.get("x-card-token"))) {
            return true;
        }
        return token.equals(request.query.get("token"));
    }

    private static boolean isAuthorized(Request request) {
        String token = AgentBridge.token;
        if (token == null || token.isEmpty()) {
            return true;
        }
        String auth = request.headers.get("authorization");
        if (auth != null && auth.equals("Bearer " + token)) {
            return true;
        }
        String header = request.headers.get("x-agent-token");
        if (token.equals(header)) {
            return true;
        }
        return token.equals(request.query.get("token"));
    }

    private static String[] pathParts(String path) {
        String clean = path;
        if (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        if (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        if (clean.isEmpty()) {
            return new String[0];
        }
        String[] raw = clean.split("/");
        String[] parts = new String[raw.length];
        for (int i = 0; i < raw.length; i++) {
            try {
                parts[i] = URLDecoder.decode(raw[i], "UTF-8");
            } catch (Throwable t) {
                parts[i] = raw[i];
            }
        }
        return parts;
    }

    private static Response json(int code, JsonObject json) {
        return new Response(code, GSON.toJson(json));
    }

    private static JsonObject error(String code, String message) {
        JsonObject json = new JsonObject();
        json.addProperty("ok", false);
        json.addProperty("error", code);
        json.addProperty("message", message);
        return json;
    }

    private static JsonObject ok(String message) {
        JsonObject json = new JsonObject();
        json.addProperty("ok", true);
        json.addProperty("result", message);
        return json;
    }

    private static void send(OutputStream out, int code, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        String reason;
        switch (code) {
            case 200:
                reason = "OK";
                break;
            case 400:
                reason = "Bad Request";
                break;
            case 401:
                reason = "Unauthorized";
                break;
            case 404:
                reason = "Not Found";
                break;
            case 405:
                reason = "Method Not Allowed";
                break;
            default:
                reason = "Internal Server Error";
                break;
        }
        String head = "HTTP/1.1 " + code + " " + reason + "\r\n"
            + "Content-Type: application/json; charset=utf-8\r\n"
            + "Content-Length: "
            + payload.length
            + "\r\n"
            + "Connection: close\r\n"
            + "\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        out.write(payload);
        out.flush();
    }

    private static final class Response {

        private final int code;
        private final String body;

        private Response(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static final class Request {

        private final String method;
        private final String path;
        private final Map<String, String> headers;
        private final Map<String, String> query;
        private final byte[] body;

        private Request(String method, String path, Map<String, String> headers, Map<String, String> query,
            byte[] body) {
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.query = query;
            this.body = body;
        }

        private String bodyText() {
            return body == null ? "" : new String(body, StandardCharsets.UTF_8);
        }

        private static Request read(InputStream in) throws IOException {
            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) {
                return null;
            }
            String[] first = requestLine.split(" ");
            if (first.length < 2) {
                return null;
            }
            String method = first[0];
            String target = first[1];
            String path = target;
            Map<String, String> query = new LinkedHashMap<String, String>();
            int q = target.indexOf('?');
            if (q >= 0) {
                path = target.substring(0, q);
                parseQuery(target.substring(q + 1), query);
            }
            Map<String, String> headers = new HashMap<String, String>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.put(
                        line.substring(0, colon)
                            .toLowerCase(),
                        line.substring(colon + 1)
                            .trim());
                }
            }
            byte[] body = new byte[0];
            String lengthHeader = headers.get("content-length");
            if (lengthHeader != null) {
                try {
                    int length = Integer.parseInt(lengthHeader.trim());
                    if (length > 0) {
                        body = new byte[length];
                        int read = 0;
                        while (read < length) {
                            int n = in.read(body, read, length - read);
                            if (n < 0) {
                                break;
                            }
                            read += n;
                        }
                    }
                } catch (Throwable ignored) {
                    // bad length
                }
            }
            return new Request(method, path, headers, query, body);
        }

        private static void parseQuery(String raw, Map<String, String> into) {
            if (raw == null || raw.isEmpty()) {
                return;
            }
            for (String pair : raw.split("&")) {
                int eq = pair.indexOf('=');
                try {
                    if (eq > 0) {
                        into.put(
                            URLDecoder.decode(pair.substring(0, eq), "UTF-8"),
                            URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
                    } else if (!pair.isEmpty()) {
                        into.put(URLDecoder.decode(pair, "UTF-8"), "");
                    }
                } catch (Throwable ignored) {
                    // bad query
                }
            }
        }

        private static String readLine(InputStream in) throws IOException {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            int previous = -1;
            int value;
            while ((value = in.read()) >= 0) {
                if (previous == '\r' && value == '\n') {
                    String line = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                    return line;
                }
                if (value == '\n' && previous != '\r') {
                    return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                }
                if (value != '\r') {
                    buffer.write(value);
                    if (buffer.size() > 16384) {
                        throw new IOException("header line too long");
                    }
                }
                previous = value;
            }
            return buffer.size() == 0 ? null : new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
