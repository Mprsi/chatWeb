package dr.chatWeb.rooms;

import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ChatRoomService {

    private final Map<String, ChatRoom> rooms = new ConcurrentHashMap<>();
    private final Map<String, String> userRoom = new ConcurrentHashMap<>(); //user -> roomName

    public synchronized String createRoom(String roomName, String creator, WebSocketSession session) {
        if (roomName == null || roomName.isBlank()) return "invalid room name";
        if (rooms.containsKey(roomName)) return "room already exists";
        ChatRoom r = new ChatRoom(roomName, creator);
        r.addMember(creator, session);
        rooms.put(roomName, r);
        userRoom.put(creator, roomName);
        return "room '" + roomName + "' created; you are admin";
    }

    public synchronized String joinRoom(String roomName, String user, WebSocketSession session) {
        ChatRoom r = rooms.get(roomName);
        if (r == null) return "room not found";
        //leave previous room if any
        String prev = userRoom.put(user, roomName);
        if (prev != null && !prev.equals(roomName)) {
            ChatRoom prevRoom = rooms.get(prev);
            if (prevRoom != null) {
                prevRoom.removeMember(user);
                if (prevRoom.isEmpty()) rooms.remove(prev);
            }
        }
        r.addMember(user, session);
        return "you joined '" + roomName + "'";
    }

    public synchronized String leaveRoom(String user) {
        String roomName = userRoom.remove(user);
        if (roomName == null) return "not in a room";
        ChatRoom r = rooms.get(roomName);
        if (r != null) {
            r.removeMember(user);
            if (r.isEmpty()) rooms.remove(roomName);
        }
        return "you left room '" + roomName + "'";
    }

    public ChatRoom getRoomOf(String user) {
        String rn = userRoom.get(user);
        return rn == null ? null : rooms.get(rn);
    }

    public Set<String> listRooms() {
        return Collections.unmodifiableSet(rooms.keySet());
    }

    public Set<String> getMembers(String roomName) {
        ChatRoom r = rooms.get(roomName);
        return r == null ? Collections.emptySet() : r.getMembers();
    }

    public synchronized String grantModerator(String roomName, String actor, String target) {
        ChatRoom r = rooms.get(roomName);
        if (r == null) return "room not found";
        if (!r.isOwner(actor)) return "only owner can grant moderators";
        if (!r.getMembers().contains(target)) return "target not in room";
        r.grantModerator(target);
        return "granted moderator to " + target;
    }

    public synchronized String revokeModerator(String roomName, String actor, String target) {
        ChatRoom r = rooms.get(roomName);
        if (r == null) return "room not found";
        if (!r.isOwner(actor)) return "only owner can revoke moderators";
        r.revokeModerator(target);
        return "revoked moderator from " + target;
    }
}
