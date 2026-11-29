/* Landing-page session authentication. */
(() => {
    const joinButton = document.querySelector(".join-button");
    const passwordInput = document.querySelector(".password-input");
    const eyeButton = document.querySelector(".eye-button");
    if (!joinButton || !passwordInput) return;

    let message = document.querySelector("[data-auth-message]");
    if (!message) {
        message = document.createElement("p");
        message.dataset.authMessage = "true";
        message.setAttribute("role", "alert");
        message.setAttribute("aria-live", "polite");
        message.style.cssText = "color:#9b1c1c;text-align:center;margin:10px 0 0;";
        joinButton.insertAdjacentElement("beforebegin", message);
    }

    eyeButton?.addEventListener("click", () => {
        const showing = passwordInput.type === "password";
        passwordInput.type = showing ? "text" : "password";
        eyeButton.setAttribute("aria-label", showing ? "Hide password" : "Show password");
    });

    async function joinSession() {
        const password = passwordInput.value.trim();
        message.textContent = "";
        if (!password) {
            message.textContent = "Please enter the session password.";
            passwordInput.focus();
            return;
        }

        joinButton.disabled = true;
        joinButton.setAttribute("aria-busy", "true");

        try {
            const result = await DropZoneAPI.request("/api/session/join", {
                method: "POST",
                body: JSON.stringify({ password })
            });

            if (!result || typeof result.token !== "string" || !result.token.trim()) {
                throw new Error("The server response did not include a session token.");
            }

            DropZoneAPI.saveToken(result.token);
            sessionStorage.setItem("dropzone_session_name", result.sessionName || "Current Session");
            window.location.assign("upload.html");
        } catch (error) {
            message.textContent = error.message || "Unable to join the session. Please try again.";
            passwordInput.focus();
        } finally {
            joinButton.disabled = false;
            joinButton.removeAttribute("aria-busy");
        }
    }

    joinButton.addEventListener("click", joinSession);
    passwordInput.addEventListener("keydown", event => {
        if (event.key === "Enter") joinSession();
    });
})();
