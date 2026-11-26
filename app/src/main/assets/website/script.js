let sessionToken = null;

// Display success or error messages
function showMessage(elementId, message, success) {
    const element = document.getElementById(elementId);

    element.textContent = message;
    element.className = success ? "success" : "error";
}

// Send authenticated API requests
async function apiRequest(url, options = {}) {
    const headers = new Headers(options.headers || {});

    if (sessionToken) {
        headers.set("Authorization", `Bearer ${sessionToken}`);
    }

    const response = await fetch(url, {
        ...options,
        headers,
        cache: "no-store"
    });

    if (response.status === 401 || response.status === 409) {
        sessionToken = null;

        document.getElementById("fileList").replaceChildren();
        document.getElementById("linkList").replaceChildren();

        showMessage(
            "joinResult",
            "Session unavailable. Please join again.",
            false
        );
    }

    return response;
}

// Join session
async function joinSession() {
    const password = document.getElementById("sessionPassword").value;

    if (!password.trim()) {
        showMessage("joinResult", "Enter the session password.", false);
        return;
    }

    sessionToken = null;

    document.getElementById("fileList").replaceChildren();
    document.getElementById("linkList").replaceChildren();

    try {
        const response = await fetch("/api/session/join", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify({ password })
        });

        const data = await response.json();

        if (!response.ok || !data.success) {
            throw new Error(data.message || "Unable to join session.");
        }

        sessionToken = data.token;

        showMessage(
            "joinResult",
            `Joined session: ${data.sessionName}`,
            true
        );

        await refreshFiles();
        await refreshLinks();

    } catch (error) {
        showMessage("joinResult", error.message, false);
    }
}

// Upload file
async function uploadFile() {
    if (!sessionToken) {
        showMessage("uploadResult", "Join the session first.", false);
        return;
    }

    const fileInput = document.getElementById("fileInput");
    const file = fileInput.files[0];

    if (!file) {
        showMessage("uploadResult", "Select a file first.", false);
        return;
    }

    const formData = new FormData();
    formData.append("file", file);

    const button = document.getElementById("uploadButton");
    button.disabled = true;

    showMessage("uploadResult", "Uploading...", true);

    try {
        const response = await apiRequest("/api/upload", {
            method: "POST",
            body: formData
        });

        const data = await response.json();

        if (!response.ok || !data.success) {
            throw new Error(data.message || "Upload failed.");
        }

        showMessage("uploadResult", data.message, true);

        fileInput.value = "";

        await refreshFiles();

    } catch (error) {
        showMessage("uploadResult", error.message, false);

    } finally {
        button.disabled = false;
    }
}

// Format file size
function formatSize(bytes) {
    if (bytes < 1024) {
        return `${bytes} B`;
    }

    if (bytes < 1024 * 1024) {
        return `${(bytes / 1024).toFixed(2)} KB`;
    }

    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

// Retrieve shared files
async function refreshFiles() {
    const fileList = document.getElementById("fileList");

    if (!sessionToken) {
        fileList.textContent = "Join the session first.";
        return;
    }

    try {
        const response = await apiRequest("/api/files");
        const data = await response.json();

        if (!response.ok || !data.success) {
            throw new Error(data.message || "Unable to retrieve files.");
        }

        fileList.replaceChildren();

        if (data.files.length === 0) {
            fileList.textContent = "No shared files.";
            return;
        }

        data.files.forEach(file => {
            const item = document.createElement("div");
            item.className = "item";

            const name = document.createElement("strong");
            name.textContent = file.name;

            const size = document.createElement("p");
            size.textContent = `Size: ${formatSize(file.size)}`;

            const type = document.createElement("p");
            type.textContent = `Type: ${file.mimeType}`;

            const button = document.createElement("button");
            button.textContent = "Download";

            button.addEventListener("click", () => {
                downloadFile(file, button);
            });

            item.append(name, size, type, button);
            fileList.appendChild(item);
        });

    } catch (error) {
        fileList.textContent = error.message;
    }
}

// Download shared file
async function downloadFile(file, button) {
    if (!sessionToken) {
        alert("Join the session first.");
        return;
    }

    button.disabled = true;
    button.textContent = "Downloading...";

    try {
        const response = await apiRequest(file.downloadUrl);

        if (!response.ok) {
            const data = await response.json();
            throw new Error(data.message || "Download failed.");
        }

        const blob = await response.blob();
        const objectUrl = URL.createObjectURL(blob);

        const anchor = document.createElement("a");
        anchor.href = objectUrl;
        anchor.download = file.name;

        document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();

        setTimeout(() => {
            URL.revokeObjectURL(objectUrl);
        }, 60000);

        button.textContent = "Downloaded!";

    } catch (error) {
        alert(error.message);
        button.textContent = "Download";

    } finally {
        button.disabled = false;
    }
}

// Share link
async function shareLink() {
    if (!sessionToken) {
        showMessage("linkResult", "Join the session first.", false);
        return;
    }

    const titleInput = document.getElementById("linkTitle");
    const urlInput = document.getElementById("linkUrl");

    const title = titleInput.value.trim();
    const url = urlInput.value.trim();

    if (!url) {
        showMessage("linkResult", "Enter a URL first.", false);
        return;
    }

    const button = document.getElementById("shareLinkButton");
    button.disabled = true;

    try {
        const response = await apiRequest("/api/links", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify({ title, url })
        });

        const data = await response.json();

        if (!response.ok || !data.success) {
            throw new Error(data.message || "Unable to share link.");
        }

        showMessage("linkResult", data.message, true);

        titleInput.value = "";
        urlInput.value = "";

        await refreshLinks();

    } catch (error) {
        showMessage("linkResult", error.message, false);

    } finally {
        button.disabled = false;
    }
}

// Retrieve shared links
async function refreshLinks() {
    const linkList = document.getElementById("linkList");

    if (!sessionToken) {
        linkList.textContent = "Join the session first.";
        return;
    }

    try {
        const response = await apiRequest("/api/links");
        const data = await response.json();

        if (!response.ok || !data.success) {
            throw new Error(data.message || "Unable to retrieve links.");
        }

        linkList.replaceChildren();

        if (data.links.length === 0) {
            linkList.textContent = "No shared links.";
            return;
        }

        data.links.forEach(link => {
            const item = document.createElement("div");
            item.className = "item";

            const title = document.createElement("strong");
            title.textContent = link.title;

            const url = document.createElement("p");
            url.textContent = link.url;

            item.append(title, url);
            linkList.appendChild(item);
        });

    } catch (error) {
        linkList.textContent = error.message;
    }
}

// Connect buttons to functions
document.getElementById("joinButton")
    .addEventListener("click", joinSession);

document.getElementById("uploadButton")
    .addEventListener("click", uploadFile);

document.getElementById("refreshFilesButton")
    .addEventListener("click", refreshFiles);

document.getElementById("shareLinkButton")
    .addEventListener("click", shareLink);

document.getElementById("refreshLinksButton")
    .addEventListener("click", refreshLinks);