(() => {
    const config = document.getElementById("session-config").dataset;
    const deadline = Number(config.deadline);
    let lastActivity = Date.now();
    let lastSent = 0;
    let ending = false;
    const activityKey = `azure-files-activity-${deadline}`;
    const sessionKey = "azure-files-session-deadline";
    let sharedStorage = true;
    try {
        localStorage.setItem(sessionKey, String(Math.max(deadline, Number(localStorage.getItem(sessionKey)) || 0)));
        localStorage.setItem(activityKey, String(lastActivity));
    } catch (error) {
        sharedStorage = false;
        console.warn("Session activity cannot be shared between browser tabs.", error);
    }
    const endSession = async () => {
        if (ending) return;
        ending = true;
        try {
            if (!sharedStorage || localStorage.getItem(sessionKey) === String(deadline)) {
                await fetch(config.logout, { method: "POST", headers: { [config.header]: config.token }, redirect: "manual" });
            }
        } finally {
            window.location.assign(config.login);
        }
    };
    const onActivity = () => {
        const now = Date.now();
        if (sharedStorage && localStorage.getItem(sessionKey) !== String(deadline)) {
            window.location.assign(config.login);
            return;
        }
        if (sharedStorage) lastActivity = Math.max(lastActivity, Number(localStorage.getItem(activityKey)) || 0);
        if (now >= deadline || now - lastActivity >= 600000) {
            endSession();
            return;
        }
        lastActivity = now;
        if (sharedStorage) localStorage.setItem(activityKey, String(now));
        if (now - lastSent >= 30000) {
            lastSent = now;
            fetch(config.activity, { method: "POST", headers: { [config.header]: config.token }, redirect: "manual" })
                .then(response => { if (!response.ok) window.location.assign(config.login); })
                .catch(() => { console.error("Could not refresh the session; check your connection."); });
        }
    };
    ["pointerdown", "keydown", "touchstart", "scroll"].forEach(event => document.addEventListener(event, onActivity, { passive: true }));
    setInterval(() => {
        if (sharedStorage) lastActivity = Math.max(lastActivity, Number(localStorage.getItem(activityKey)) || 0);
        if (Date.now() >= deadline || Date.now() - lastActivity >= 600000) endSession();
    }, 1000);
})();
