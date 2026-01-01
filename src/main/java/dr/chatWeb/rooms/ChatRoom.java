package dr.chatWeb.rooms;

import org.springframework.web.socket.WebSocketSession;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ChatRoom {

    private final String name;
    private final String owner;
    private final Map<String, WebSocketSession> members = new ConcurrentHashMap<>();
    private final Set<String> moderators = Collections.synchronizedSet(new HashSet<>());

    public ChatRoom(String name, String owner) {
        this.name = name;
        this.owner = owner;
        moderators.add(owner); //owner is admin
    }

    public String getName() { return name; }
    public String getOwner() { return owner; }

    public void addMember(String user, WebSocketSession session) {
        members.put(user, session);
    }

    public void removeMember(String user) {
        members.remove(user);
        moderators.remove(user);
    }

    public boolean isEmpty() {
        return members.isEmpty();
    }

    public Set<String> getMembers() {
        return Collections.unmodifiableSet(members.keySet());
    }

    public WebSocketSession getSession(String user) {
        return members.get(user);
    }

    public boolean isOwner(String user) {
        return owner.equals(user);
    }

    public void grantModerator(String user) { moderators.add(user); }
    public void revokeModerator(String user) { moderators.remove(user); }
    public boolean isModerator(String user) { return moderators.contains(user); }

    public void broadcastToMembers(String msg) {
        for (WebSocketSession s : members.values()) {
            try { if (s != null && s.isOpen()) s.sendMessage(new org.springframework.web.socket.TextMessage(msg)); }
            catch (Exception ignored) {}
        }
    }

    public void broadcastSystem(String msg) {
        broadcastToMembers("[system] " + msg);
    }


    public String getUserRole(String user) {
        if (isOwner(user)) return "owner";
        if (isModerator(user)) return "moderator";
        return "member";
    }

    public List<String> getMembersWithRoles() {
        List<String> res = new ArrayList<>();
        for (String u : members.keySet()) {
            res.add(u + " (" + getUserRole(u) + ")");
        }
        return res;
    }

    public String formatUser(String user) {
        if (isOwner(user)) return "[owner] " + user;
        if (isModerator(user)) return "[mod] " + user;
        return user;
    }

}
