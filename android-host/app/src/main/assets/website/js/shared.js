/* files and links tabs */

const tabButtons = document.querySelectorAll("[data-tab]");
const filesPanel = document.getElementById("sharedFiles");
const linksPanel = document.getElementById("sharedLinks");

function selectTab(selectedTab) {
    tabButtons.forEach(button => {
        const isActive = button.dataset.tab === selectedTab;

        button.classList.toggle("active", isActive);
        button.setAttribute("aria-selected", String(isActive));

        const icon = button.querySelector(".tab-icon");

        if (icon) {
            const iconName = button.dataset.tab === "files" ? "files" : "link";
            icon.src = `assets/icon/icon_${iconName}_${isActive ? "on" : "off"}.png`;
        }
    });

    filesPanel.hidden = selectedTab !== "files";
    linksPanel.hidden = selectedTab !== "links";
}

tabButtons.forEach(button => {
    button.addEventListener("click", () => {
        selectTab(button.dataset.tab);
    });
});


/* shared content elements */

const MAX_REFRESH_INTERVAL = 5000;

let isLoadingFiles = false;
let isLoadingLinks = false;

function getSessionToken() {
    const token = DropZoneAPI.getToken();

    if (!token) {
        window.dispatchEvent(new Event("dropzone:session-expired"));
        return null;
    }

    return token;
}

function handleSessionError(status) {
    if (status === 401 || status === 409) {
        window.dispatchEvent(new Event("dropzone:session-expired"));
        DropZoneAPI.clearToken();
        return true;
    }

    return false;
}


/* image thumbnail cache */

const thumbnailCache = new Map();

async function loadImageThumbnail(file, thumbnail) {
    try {
        const token = getSessionToken();
        if (!token) return;

        let imageUrlPromise = thumbnailCache.get(file.id);

        if (!imageUrlPromise) {
            imageUrlPromise = (async () => {
                const response = await fetch(
                    `/api/files/${encodeURIComponent(file.id)}/download`,
                    {
                        headers: {
                            Authorization: `Bearer ${token}`
                        }
                    }
                );

                if (handleSessionError(response.status)) {
                    throw new Error("Session expired.");
                }

                if (!response.ok) {
                    throw new Error("Could not load image preview.");
                }

                const blob = await response.blob();
                return URL.createObjectURL(blob);
            })();

            thumbnailCache.set(file.id, imageUrlPromise);
        }

        const imageUrl = await imageUrlPromise;

        const image = document.createElement("img");
        image.src = imageUrl;
        image.alt = `Preview of ${file.name}`;
        image.loading = "lazy";

        thumbnail.replaceChildren(image);

    } catch (error) {
        thumbnailCache.delete(file.id);

        console.error("Image thumbnail error:", error);

        if (thumbnail.isConnected) {
            thumbnail.replaceChildren(
                DropZoneCommon.createFileTypeIcon("image")
            );
        }
    }
}

/* create shared file card */

function createFileCard(file) {
    const card = document.createElement("article");
    card.className = "shared-card";
    card.dataset.fileId = file.id;

    const category = DropZoneCommon.getFileCategory(file);

    const thumbnail = document.createElement("div");
    thumbnail.className = "file-thumbnail";

    if (category === "image") {
        thumbnail.setAttribute("aria-label", `Image preview: ${file.name}`);

        const placeholder = document.createElement("span");
        placeholder.className = "thumbnail-loading";
        placeholder.textContent = "IMG";

        thumbnail.append(placeholder);
        loadImageThumbnail(file, thumbnail);

    } else {
        thumbnail.append(
            DropZoneCommon.createFileTypeIcon(category)
        );
    }

    const details = document.createElement("div");
    details.className = "file-details";

    const name = document.createElement("h3");
    name.textContent = file.name;

    const metadata = document.createElement("p");
    metadata.className = "uploaded-file-metadata";

    const sizeAndType = document.createElement("span");
    sizeAndType.textContent =
        `${DropZoneCommon.formatFileSize(file.size)} · ${DropZoneCommon.getFileExtension(file.name)}`;

    const timestamp = document.createElement("span");
    timestamp.className = "file-timestamp";
    timestamp.textContent =
        DropZoneCommon.formatUploadDate(file.uploadedAt);

    metadata.append(sizeAndType, timestamp);
    details.append(name, metadata);

    const actions = document.createElement("div");
    actions.className = "file-actions";

    const downloadButton = document.createElement("button");
    downloadButton.className = "download-button";
    downloadButton.type = "button";
    downloadButton.dataset.downloadId = file.id;
    downloadButton.setAttribute("aria-label", `Download ${file.name}`);

    downloadButton.innerHTML = `
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor"
             stroke-width="2" stroke-linecap="round" stroke-linejoin="round"
             aria-hidden="true">
            <path d="M12 3v12"></path>
            <path d="m7 10 5 5 5-5"></path>
            <path d="M4 17v3h16v-3"></path>
        </svg>
        <span>Download</span>
    `;

    actions.append(downloadButton);

    const progress = document.createElement("p");
    progress.className = "download-progress";
    progress.hidden = true;
    progress.setAttribute("aria-live", "polite");

    card.append(thumbnail, details, actions, progress);

    return card;
}

/* render shared files */

function renderFiles(files) {
    filesPanel.replaceChildren();

    if (files.length === 0) {
        const emptyMessage = document.createElement("p");
        emptyMessage.className = "shared-empty-message";
        emptyMessage.textContent = "No files have been shared in this session yet.";
        filesPanel.append(emptyMessage);
        return;
    }

    files.forEach(file => {
        filesPanel.append(createFileCard(file));
    });
}


/* retrieve shared files */

async function loadSharedFiles() {
    if (isLoadingFiles) return;

    const token = getSessionToken();
    if (!token) return;

    isLoadingFiles = true;

    try {
        const response = await fetch("/api/files", {
            method: "GET",
            headers: {
                Authorization: `Bearer ${token}`
            }
        });

        if (handleSessionError(response.status)) return;

        const data = await response.json();

        if (!response.ok || data.success !== true) {
            throw new Error(data.message || "Could not retrieve shared files.");
        }

        renderFiles(Array.isArray(data.files) ? data.files : []);

    } catch (error) {
        console.error("Failed to retrieve shared files:", error);

        if (!filesPanel.querySelector(".shared-error-message")) {
            const errorMessage = document.createElement("p");
            errorMessage.className = "shared-error-message";
            errorMessage.textContent = "Unable to load shared files. Retrying shortly.";
            filesPanel.append(errorMessage);
        }

    } finally {
        isLoadingFiles = false;
    }
}


/* download shared file */

async function downloadSharedFile(fileId, button) {
    const token = getSessionToken();
    if (!token) return;

    const card = button.closest(".shared-card");
    const progress = card.querySelector(".download-progress");
    const buttonLabel = button.querySelector("span");

    const originalLabel = buttonLabel.textContent;

    button.disabled = true;
    buttonLabel.textContent = "Preparing...";
    progress.hidden = false;
    progress.textContent = "Starting download...";

    try {
        const response = await fetch(`/api/files/${encodeURIComponent(fileId)}/download`, {
            method: "GET",
            headers: {
                Authorization: `Bearer ${token}`
            }
        });

        if (handleSessionError(response.status)) return;

        if (!response.ok) {
            let message = "Download failed.";

            try {
                const errorData = await response.json();
                message = errorData.message || message;
            } catch {
                // response was not JSON
            }

            throw new Error(message);
        }

        const contentLength = Number(response.headers.get("Content-Length")) || 0;

        let blob;

        if (response.body && response.body.getReader) {
            const reader = response.body.getReader();
            const chunks = [];
            let received = 0;

            while (true) {
                const { done, value } = await reader.read();

                if (done) break;

                chunks.push(value);
                received += value.length;

                if (contentLength > 0) {
                    const percentage = Math.round(
                        (received / contentLength) * 100
                    );

                    progress.textContent = `Downloading... ${percentage}%`;
                    buttonLabel.textContent = `${percentage}%`;
                } else {
                    progress.textContent =
                        `Downloaded ${DropZoneCommon.formatFileSize(received)}`;
                    buttonLabel.textContent = "Downloading...";
                }
            }

            blob = new Blob(chunks, {
                type: response.headers.get("Content-Type") || "application/octet-stream"
            });

        } else {
            blob = await response.blob();
            progress.textContent = "Download complete.";
        }

        const fileName = card.querySelector(".file-details h3").textContent;
        const objectUrl = URL.createObjectURL(blob);

        const downloadLink = document.createElement("a");
        downloadLink.href = objectUrl;
        downloadLink.download = fileName;

        document.body.append(downloadLink);
        downloadLink.click();
        downloadLink.remove();

        URL.revokeObjectURL(objectUrl);

        progress.textContent = "Download complete.";

    } catch (error) {
        console.error("File download failed:", error);
        progress.textContent = error.message;
        if (DropZoneAPI.getToken()) {
            alert(error.message);
        }

    } finally {
        button.disabled = false;
        buttonLabel.textContent = originalLabel;
    }
}


/* download button events */

filesPanel.addEventListener("click", event => {
    const button = event.target.closest("[data-download-id]");

    if (!button) return;

    downloadSharedFile(button.dataset.downloadId, button);
});


/* create shared link card */

function createLinkCard(link) {
    const card = document.createElement("article");
    card.className = "shared-card link-card";

    const icon = document.createElement("img");
    icon.src = "assets/icon/icon_link_off.png";
    icon.alt = "";
    icon.className = "link-symbol";

    const details = document.createElement("div");
    details.className = "file-details link-details";

    const heading = document.createElement("h3");
    heading.textContent = link.title || link.url;

    const url = document.createElement("a");
    url.href = link.url;
    url.target = "_blank";
    url.rel = "noopener noreferrer";
    url.textContent = link.url;

    details.append(heading, url);

    const openLink = document.createElement("a");
    openLink.className = "upload-link-open";
    openLink.href = link.url;
    openLink.target = "_blank";
    openLink.rel = "noopener noreferrer";
    openLink.setAttribute("aria-label", `Open ${link.title || link.url}`);

    openLink.innerHTML = `
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor"
             stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"
             aria-hidden="true">
            <path d="M14 3h7v7"></path>
            <path d="M10 14 21 3"></path>
            <path d="M19 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6"></path>
        </svg>
    `;

    card.append(icon, details, openLink);

    return card;
}


/* render shared links */

function renderLinks(links) {
    linksPanel.replaceChildren();

    if (links.length === 0) {
        const emptyMessage = document.createElement("p");
        emptyMessage.className = "shared-empty-message";
        emptyMessage.textContent = "No links have been shared in this session yet.";
        linksPanel.append(emptyMessage);
        return;
    }

    links.forEach(link => {
        linksPanel.append(createLinkCard(link));
    });
}


/* retrieve shared links */

async function loadSharedLinks() {
    if (isLoadingLinks) return;

    const token = getSessionToken();
    if (!token) return;

    isLoadingLinks = true;

    try {
        const response = await fetch("/api/links", {
            method: "GET",
            headers: {
                Authorization: `Bearer ${token}`
            }
        });

        if (handleSessionError(response.status)) return;

        const data = await response.json();

        if (!response.ok || data.success !== true) {
            throw new Error(data.message || "Could not retrieve shared links.");
        }

        renderLinks(Array.isArray(data.links) ? data.links : []);

    } catch (error) {
        console.error("Failed to retrieve shared links:", error);

        if (!linksPanel.querySelector(".shared-error-message")) {
            const errorMessage = document.createElement("p");
            errorMessage.className = "shared-error-message";
            errorMessage.textContent = "Unable to load shared links. Retrying shortly.";
            linksPanel.append(errorMessage);
        }

    } finally {
        isLoadingLinks = false;
    }
}

/* initialize shared page */

selectTab("files");

loadSharedFiles();
loadSharedLinks();

setInterval(() => {
    if (
        document.visibilityState === "visible" &&
        DropZoneAPI.getToken()
    ) {
        loadSharedFiles();
        loadSharedLinks();
    }
}, MAX_REFRESH_INTERVAL);