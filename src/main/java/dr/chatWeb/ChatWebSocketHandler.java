package dr.chatWeb;

import dr.chatWeb.rooms.ChatRoom;
import dr.chatWeb.rooms.ChatRoomService;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.security.Principal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ChatWebSocketHandler extends TextWebSocketHandler {

    private final ChatRoomService roomService;

    private static final Set<WebSocketSession> sessions = Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, WebSocketSession> userSessions = new ConcurrentHashMap<>();

    public ChatWebSocketHandler(ChatRoomService roomService) {
        this.roomService = roomService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        Principal p = session.getPrincipal();
        if (p != null) {
            userSessions.put(p.getName(), session);
            broadcastSystem(p.getName() + " joined");
            broadcastOnlineUsers();
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload().trim();
        Principal p = session.getPrincipal();
        String sender = (p != null) ? p.getName() : "anonymous";

        if (payload.isEmpty()) return;

        //local command (/clear)

        //Room commands:/create, /join, /leave, /rooms, /who, /grant, /revoke
        if (payload.startsWith("/create ")) {
            String room = payload.substring(8).trim();
            String res = roomService.createRoom(room, sender, session);
            session.sendMessage(new TextMessage("[system] " + res));
            // notify room members (creator only at this moment)
            ChatRoom r = roomService.getRoomOf(sender);
            if (r != null) r.broadcastSystem(sender + " created and joined the room");
            broadcastOnlineUsers();
            return;
        }

        if (payload.startsWith("/join ")) {
            String room = payload.substring(6).trim();
            String res = roomService.joinRoom(room, sender, session);
            session.sendMessage(new TextMessage("[system] " + res));
            ChatRoom r = roomService.getRoomOf(sender);
            if (r != null) {
                r.broadcastSystem(sender + " joined the room");
                // send member list to joined user
                session.sendMessage(new TextMessage("[system] users: " + String.join(", ", r.getMembers())));
            }
            return;
        }

        if (payload.equals("/leave")) {
            ChatRoom r = roomService.getRoomOf(sender);
            String res = roomService.leaveRoom(sender);
            session.sendMessage(new TextMessage("[system] " + res));
            if (r != null) {
                r.broadcastSystem(sender + " left the room");
            }
            return;
        }

        if (payload.equals("/rooms")) {
            Set<String> rs = roomService.listRooms();
            session.sendMessage(new TextMessage("[system] rooms: " + (rs.isEmpty() ? "none" : String.join(", ", rs))));
            return;
        }

        if (payload.equals("/who")) {
            ChatRoom r = roomService.getRoomOf(sender);
            if (r == null) {
                session.sendMessage(new TextMessage("[system] you are in the lobby"));
            } else {
                session.sendMessage(new TextMessage(
                        "[system] users in " + r.getName() + ": " +
                                String.join(", ", r.getMembersWithRoles())
                ));

            }
            return;
        }

        if (payload.startsWith("/grant ")) {
            String[] parts = payload.split("\\s+", 3);
            if (parts.length < 3) {
                session.sendMessage(new TextMessage("[system] usage: /grant <user> <role>"));
                return;
            }
            String target = parts[1];
            String role = parts[2];
            ChatRoom r = roomService.getRoomOf(sender);
            if (r == null) {
                session.sendMessage(new TextMessage("[system] join a room first"));
                return;
            }
            String res = roomService.grantModerator(r.getName(), sender, target);
            session.sendMessage(new TextMessage("[system] " + res));
            WebSocketSession ts = userSessions.get(target);
            if (ts != null && ts.isOpen()) ts.sendMessage(new TextMessage("[system] you were granted moderator in " + r.getName()));
            return;
        }

        if (payload.startsWith("/revoke ")) {
            String[] parts = payload.split("\\s+", 3);
            if (parts.length < 3) {
                session.sendMessage(new TextMessage("[system] usage: /revoke <user> <role>"));
                return;
            }
            String target = parts[1];
            String role = parts[2];
            ChatRoom r = roomService.getRoomOf(sender);
            if (r == null) {
                session.sendMessage(new TextMessage("[system] join a room first"));
                return;
            }
            String res = roomService.revokeModerator(r.getName(), sender, target);
            session.sendMessage(new TextMessage("[system] " + res));
            WebSocketSession ts = userSessions.get(target);
            if (ts != null && ts.isOpen()) ts.sendMessage(new TextMessage("[system] your moderator role revoked in " + r.getName()));
            return;
        }

        //commands /users, /help, /w

        if (payload.equals("/users")) {
            session.sendMessage(new TextMessage("[system] online: " + String.join(", ", userSessions.keySet())));
            return;
        }

        if (payload.equals("/help")) {
            session.sendMessage(new TextMessage("[system] available commands:\n"
                    + "/users - list online users\n"
                    + "/w <user> <message> - send private message\n"
                    + "/create <room> - create a room (you become admin)\n"
                    + "/join <room> - join existing room\n"
                    + "/leave - leave current room\n"
                    + "/rooms - list rooms\n"
                    + "/who - list users in current room\n"
                    + "/grant <user> <role> - (owner) grant moderator\n"
                    + "/revoke <user> <role> - (owner) revoke moderator\n"
                    + "/help - show this help"));
            return;
        }

        if (payload.startsWith("/w ")) {
            String[] parts = payload.split(" ", 3);
            if (parts.length < 3) {
                session.sendMessage(new TextMessage("[system] usage: /w username message"));
                return;
            }
            String target = parts[1];
            String msg = parts[2];
            WebSocketSession targetSession = userSessions.get(target);
            if (targetSession != null && targetSession.isOpen()) {
                targetSession.sendMessage(new TextMessage("[private] " + sender + ": " + msg));
                session.sendMessage(new TextMessage("[private to " + target + "] " + sender + ": " + msg));
            } else {
                session.sendMessage(new TextMessage("[system] user '" + target + "' not online"));
            }
            return;
        }

        ChatRoom r = roomService.getRoomOf(sender);
        if (r != null) {
            r.broadcastToMembers(r.formatUser(sender) + ": " + payload);
        } else {
            broadcastPublic(sender + ": " + payload);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
        Principal p = session.getPrincipal();
        if (p != null) {
            String user = p.getName();
            userSessions.remove(user);
            // leave room if present
            ChatRoom r = roomService.getRoomOf(user);
            if (r != null) {
                roomService.leaveRoom(user);
                r.broadcastSystem(user + " left the room");
            }
            broadcastSystem(user + " left");
            broadcastOnlineUsers();
        }
    }

    private void broadcastPublic(String msg) {
        synchronized (sessions) {
            for (WebSocketSession s : sessions) {
                try {
                    if (!s.isOpen()) continue;

                    Principal p = s.getPrincipal();
                    if (p == null) continue;

                    if (roomService.getRoomOf(p.getName()) != null) continue;

                    s.sendMessage(new TextMessage(msg));
                } catch (Exception ignored) {}
            }
        }
    }

    private void broadcastSystem(String msg) {
        broadcastPublic("[system] " + msg);
    }

    private void broadcastOnlineUsers() {
        broadcastSystem("online: " + String.join(", ", userSessions.keySet()));
    }
}
