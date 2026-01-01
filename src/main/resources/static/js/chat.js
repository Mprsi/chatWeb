//client-side logic for WebSocket chat

(() => {
    const chatEl = document.getElementById("chat");
    const msgInput = document.getElementById("msg");
    const sendBtn = document.getElementById("sendBtn");
    const userSpan = document.getElementById("user");
    const roomSpan = document.getElementById("room");

    let myName = "anonymous";
    let currentRoom = "";

    fetch("/me")
        .then(r => r.text())
        .then(name => {
            myName = name || "anonymous";
            userSpan.innerText = myName;
        })
        .catch(() => { myName = "anonymous"; userSpan.innerText = myName; });

    // Open WS connection
    const ws = new WebSocket((location.protocol === "https:" ? "wss://" : "ws://") + location.host + "/chat");

    ws.onopen = () => addSystem("[system] connected");
    ws.onclose = () => addSystem("[system] disconnected");
    ws.onmessage = e => handleIncoming(e.data);

    sendBtn.addEventListener("click", send);
    msgInput.addEventListener("keydown", (ev) => { if (ev.key === "Enter") send(); });

    function send() {
        const m = msgInput.value.trim();
        if (!m) return;

        if (m === "/clear") {
            chatEl.innerHTML = "";
            msgInput.value = "";
            return;
        }

        if (ws.readyState === WebSocket.OPEN) {
            ws.send(m);
        } else {
            addSystem("[system] connection not open");
        }
        msgInput.value = "";
    }

    function handleIncoming(text) {
        if (!text) return;

        if (text.startsWith("[system]")) {
            addSystem(text);

            const joinPrefix = "[system] you joined '";
            if (text.startsWith(joinPrefix)) {
                const room = text.substring(joinPrefix.length, text.lastIndexOf("'"));
                currentRoom = room || "";
                updateRoomLabel();
                return;
            }

            const leftPrefix = "[system] you left room '";
            if (text.startsWith(leftPrefix)) {
                currentRoom = "";
                updateRoomLabel();
                return;
            }

            const usersPrefix = "[system] users: ";
            if (text.startsWith(usersPrefix)) {
                // no change to room label, just show the users
                return;
            }

            return;
        }

        //private messages
        if (text.startsWith("[private]") || text.startsWith("[private to")) {
            addPrivate(text);
            return;
        }

        //username: message
        const idx = text.indexOf(": ");
        if (idx > 0) {
            const user = text.substring(0, idx);
            const body = text.substring(idx + 2);
            if (user === myName) {
                addYou(user + ": " + body);
            } else {
                addOther(user + ": " + body);
            }
            return;
        }

        addOther(text);
    }

    function addSystem(text) {
        chatEl.innerHTML += "<div class='msg-system'>" + escapeHtml(text) + "</div>\n";
        scrollBottom();
    }

    function addPrivate(text) {
        chatEl.innerHTML += "<div class='msg-private'>" + escapeHtml(text) + "</div>\n";
        scrollBottom();
    }

    function addYou(text) {
        chatEl.innerHTML += "<div class='msg-you'>" + escapeHtml(text) + "</div>\n";
        scrollBottom();
    }

    function addOther(text) {
        chatEl.innerHTML += "<div class='msg-other'>" + escapeHtml(text) + "</div>\n";
        scrollBottom();
    }

    function scrollBottom() { chatEl.scrollTop = chatEl.scrollHeight; }

    function updateRoomLabel() {
        roomSpan.innerText = currentRoom ? ("Room: " + currentRoom) : "";
    }

    function escapeHtml(s) {
        if (!s) return "";
        return s.replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;");
    }

})();
