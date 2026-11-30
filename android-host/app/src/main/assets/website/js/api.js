/* dropzone api helper
 * all api paths are relative so the website can be served by the kotlin host.
 * the session-join endpoint is public; all other api endpoints require a token.
 */

const DropZoneAPI = (() => {
    const TOKEN_KEY = "dropzone_session_token";
    const JOIN_PATH = "/api/session/join";

    function getToken() {
        return sessionStorage.getItem(TOKEN_KEY);
    }

    function saveToken(token) {
        if (!token) {
            throw new Error("A valid session token was not provided.");
        }

        if (getToken() !== token) {
            sessionStorage.removeItem("dropzone_uploaded_files");
            sessionStorage.removeItem("dropzone_uploaded_links");
        }

        sessionStorage.setItem(TOKEN_KEY, token);
    }

    function clearToken() {
        sessionStorage.removeItem(TOKEN_KEY);
        sessionStorage.removeItem("dropzone_session_name");
        sessionStorage.removeItem("dropzone_uploaded_files");
        sessionStorage.removeItem("dropzone_uploaded_links");
    }

    function isJoinPage() {
        const page = window.location.pathname.split("/").pop();

        return page === "" || page === "index.html";
    }

    function redirectToJoin() {
        clearToken();

        if (!isJoinPage()) {
            window.location.replace("index.html");
        }
    }

    function handleExpiredSession(status) {
        if (status !== 401 && status !== 409) return;

        window.dispatchEvent(new Event("dropzone:session-expired"));
        clearToken();
    }

    /* check whether the current session is still valid  */

    async function validatePageSession() {
        if (isJoinPage()) return;

        const token = getToken();

        if (!token) {
            redirectToJoin();
            return;
        }

        try {
            const response = await fetch("/api/files", {
                method: "GET",
                headers: {
                    Authorization: `Bearer ${token}`
                },
                cache: "no-store"
            });

            if (response.status === 401 || response.status === 409) {
                handleExpiredSession(response.status);
            }

        } catch (error) {
            console.error("Unable to validate session:", error);
        }
    }

    /* validate on initial page load and browser history restoration */

    window.addEventListener("pageshow", () => {
        validatePageSession();
    });

    /* send api requests */

    async function request(path, options = {}) {
        if (typeof path !== "string" || !path.startsWith("/api/")) {
            throw new Error("API requests must use a relative /api/ path.");
        }

        const isPublicJoin = path === JOIN_PATH;
        const headers = new Headers(options.headers || {});
        const token = getToken();

        if (!isPublicJoin) {
            if (!token) {
                window.dispatchEvent(new Event("dropzone:session-expired"));

                throw new Error("Please join the session before continuing.");
            }

            headers.set("Authorization", `Bearer ${token}`);

        } else {
            headers.delete("Authorization");
        }

        const bodyIsFormData =
            typeof FormData !== "undefined" &&
            options.body instanceof FormData;

        const bodyIsString = typeof options.body === "string";

        if (bodyIsString && !headers.has("Content-Type")) {
            headers.set("Content-Type", "application/json");
        }

        if (bodyIsFormData) {
            headers.delete("Content-Type");
        }

        let response;

        try {
            response = await fetch(path, {
                ...options,
                headers
            });

        } catch (error) {
            throw new Error(
                "Cannot connect to the DropZone host. Check that the host server is running and that you are connected to its Wi-Fi network."
            );
        }

        const contentType = response.headers.get("content-type") || "";

        let data = null;

        if (contentType.includes("application/json")) {
            data = await response.json().catch(() => null);

        } else if (response.status !== 204) {
            data = await response.text().catch(() => "");
        }

        if (!response.ok || data?.success === false) {

            if (!isPublicJoin) {
                handleExpiredSession(response.status);
            }

            const message =
                data && typeof data === "object" && data.message
                    ? data.message
                    : `The request failed (${response.status}).`;

            const error = new Error(message);

            error.status = response.status;
            error.response = data;

            throw error;
        }

        return data;
    }

    return {
        request,
        getToken,
        saveToken,
        clearToken,
        validatePageSession
    };

})();