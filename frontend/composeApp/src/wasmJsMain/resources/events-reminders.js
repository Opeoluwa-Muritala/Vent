(function () {
    "use strict";
    const timers = new Map();
    function clear() {
        timers.forEach(timer => clearTimeout(timer));
        timers.clear();
    }
    function schedule(payload) {
        clear();
        const entries = JSON.parse(payload);
        entries.forEach(entry => {
            const timestamp = Number(entry.timestamp);
            const delay = timestamp - Date.now();
            if (!Number.isFinite(delay) || delay <= 0) return;
            function arm() {
                const remaining = timestamp - Date.now();
                if (remaining > 2147483647) {
                    timers.set(entry.key, setTimeout(arm, 2147483647));
                    return;
                }
                timers.set(entry.key, setTimeout(() => {
                    timers.delete(entry.key);
                    if ("Notification" in window && Notification.permission === "granted" && document.hidden) {
                        const notification = new Notification("Events reminder", { body: String(entry.title).slice(0, 160), tag: "events-reminder-" + entry.key });
                        notification.onclick = () => { window.focus(); notification.close(); };
                    }
                }, Math.max(0, remaining)));
            }
            arm();
        });
    }
    window.eventsReminders = { schedule, clear };
})();
