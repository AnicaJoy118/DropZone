/* SHARED FILE UTILITIES AND UI */

/* FILE SIZE FORMATTING */

function formatFileSize(bytes) {
    if (bytes < 1024) return `${bytes} B`;

    if (bytes < 1024 * 1024) {
        return `${(bytes / 1024).toFixed(1)} KB`;
    }

    if (bytes < 1024 * 1024 * 1024) {
        return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    }

    return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`;
}

/* UPLOAD DATE FORMATTING */

function formatUploadDate(dateString) {
    const date = new Date(dateString);

    if (Number.isNaN(date.getTime())) {
        return "Recently uploaded";
    }

    return date.toLocaleString("en-US", {
        year: "numeric",
        month: "numeric",
        day: "numeric",
        hour: "numeric",
        minute: "2-digit",
        hour12: true
    });
}

/* FILE CATEGORY DETECTION */

function getFileCategory(file) {
    const name = file.name.toLowerCase();
    const mime = (file.mimeType || file.type || "").toLowerCase();

    if (mime.startsWith("image/")) return "image";
    if (mime.startsWith("video/")) return "video";
    if (mime.startsWith("audio/")) return "audio";

    if (mime.includes("pdf") || name.endsWith(".pdf")) {
        return "pdf";
    }

    if (/\.(doc|docx)$/.test(name) || mime.includes("word")) {
        return "document";
    }

    if (/\.(xls|xlsx|csv)$/.test(name) || mime.includes("sheet")) {
        return "spreadsheet";
    }

    if (/\.(zip|rar|7z)$/.test(name) || mime.includes("zip")) {
        return "archive";
    }

    return "file";
}


/* FILE EXTENSION */

function getFileExtension(fileName) {
    const parts = fileName.split(".");
    return parts.length > 1 ? parts.pop().toUpperCase() : "FILE";
}

/* FILE TYPE ICONS */

function createFileTypeIcon(category) {
    const icon = document.createElement("img");

    const iconPaths = {
        pdf: "assets/icon/icon_upload_pdf.png",
        video: "assets/icon/icon_upload_vid.png",
        image: "assets/icon/icon_upload_misc.png",
        audio: "assets/icon/icon_upload_misc.png",
        document: "assets/icon/icon_upload_misc.png",
        spreadsheet: "assets/icon/icon_upload_misc.png",
        archive: "assets/icon/icon_upload_misc.png",
        file: "assets/icon/icon_upload_misc.png"
    };

    icon.src = iconPaths[category] || iconPaths.file;
    icon.alt = "";
    icon.className = "file-type-icon";
    icon.setAttribute("aria-hidden", "true");

    return icon;
}

/* MOBILE DRAWER AND LEAVE SESSION */

function setupSharedNavigation() {
    const sessionNameElement = document.getElementById("sessionName");
    const sessionName = sessionStorage.getItem("dropzone_session_name");

    if (sessionNameElement && sessionName) {
        const label = document.createElement("span");
        label.className = "session-name-label";
        label.textContent = "Session Name:";

        const value = document.createElement("span");
        value.className = "session-name-value";
        value.textContent = sessionName;

        sessionNameElement.replaceChildren(label, value);
    }
    
        /* shared help button and popup */

    const desktopHeader = document.querySelector(".shared-header");
    const desktopStatus = desktopHeader?.querySelector(".connection-status");
    const mobileStatus = document.querySelector(".mobile-status");

        /* monitor the host connection */

    let connectionFailures = 0;
    let hostDisconnected = false;
    let connectionCheckInProgress = false;

    const CONNECTION_TIMEOUT = 4000;

    async function checkHostConnection() {
        if (hostDisconnected || connectionCheckInProgress) return;

        const token = DropZoneAPI.getToken();

        if (!token) return;

        connectionCheckInProgress = true;

        const controller = new AbortController();
        const timeoutId = setTimeout(
            () => controller.abort(),
            CONNECTION_TIMEOUT
        );

        try {
            const response = await fetch("/api/files", {
                method: "GET",
                headers: {
                    Authorization: `Bearer ${token}`
                },
                cache: "no-store",
                signal: controller.signal
            });

            if (response.status === 401 || response.status === 409) {
                updateConnectionStatus(false);
                showHostDisconnectedPopup();
                return;
            }

            if (!response.ok) {
                throw new Error("Host connection check failed.");
            }

            connectionFailures = 0;
            updateConnectionStatus(true);

        } catch (error) {
            connectionFailures++;

            if (connectionFailures >= 2) {
                updateConnectionStatus(false);
                showHostDisconnectedPopup();
            }
        } finally {
            clearTimeout(timeoutId);
            connectionCheckInProgress = false;
        }
    }

    function updateConnectionStatus(isConnected) {
        document.querySelectorAll(".connection-status").forEach(status => {
            const dot = status.querySelector(".status-dot");

            const textNode = Array.from(status.childNodes).find(
                node => node.nodeType === Node.TEXT_NODE && node.textContent.trim()
            );

            if (textNode) {
                textNode.textContent = isConnected
                    ? "Connected to Host"
                    : "Host Unreachable";
            }

            status.classList.toggle("is-disconnected", !isConnected);
        });
    }

    function showHostDisconnectedPopup() {
        if (hostDisconnected) return;

        hostDisconnected = true;

        DropZoneAPI.clearToken();
        sessionStorage.removeItem("dropzone_session_name");

        updateConnectionStatus(false);

        const overlay = document.createElement("div");
        overlay.className = "confirmation-overlay is-open";
        overlay.id = "hostDisconnectedOverlay";
        overlay.setAttribute("aria-hidden", "false");

        overlay.innerHTML = `
            <section class="confirmation-modal"
                role="alertdialog"
                aria-modal="true"
                aria-labelledby="hostDisconnectedTitle">

                <h2 id="hostDisconnectedTitle">Host Disconnected</h2>

                <p>
                    The host has ended the session or is no longer reachable.
                    Please close this page and scan the host's QR code
                    or enter the session link again once sharing is available.
                </p>
            </section>
        `;

        overlay.style.zIndex = "9999";
        document.body.appendChild(overlay);

        Array.from(document.body.children).forEach(element => {
            if (element !== overlay && element.tagName !== "SCRIPT") {
                element.inert = true;
            }
        });
    }

    window.addEventListener(
        "dropzone:session-expired",
        showHostDisconnectedPopup
    );

    checkHostConnection();
    setInterval(checkHostConnection, 5000);

    const helpButtonHTML = `
        <svg
            class="help-icon"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
            aria-hidden="true"
        >
            <circle cx="12" cy="12" r="9"></circle>
            <path d="M9.6 9a2.5 2.5 0 1 1 4.2 1.8c-1 .9-1.8 1.2-1.8 2.7"></path>
            <path d="M12 17h.01"></path>
        </svg>
        <span>Help</span>
    `;

    function createHelpButton() {
        const button = document.createElement("button");

        button.type = "button";
        button.className = "help-button";
        button.setAttribute("aria-haspopup", "dialog");
        button.innerHTML = helpButtonHTML;

        return button;
    }

    if (desktopStatus) {
        const headerActions = document.createElement("div");
        headerActions.className = "header-actions";

        desktopHeader.insertBefore(headerActions, desktopStatus);
        headerActions.appendChild(desktopStatus);
        headerActions.appendChild(createHelpButton());
    }

    if (mobileStatus) {
        const connectionStatus = document.createElement("div");
        connectionStatus.className = "connection-status";

        while (mobileStatus.firstChild) {
            connectionStatus.appendChild(mobileStatus.firstChild);
        }

        mobileStatus.appendChild(connectionStatus);
        mobileStatus.appendChild(createHelpButton());
    }

    const helpOverlay = document.createElement("div");
    helpOverlay.className = "help-overlay";
    helpOverlay.id = "helpOverlay";
    helpOverlay.setAttribute("aria-hidden", "true");

    helpOverlay.innerHTML = `
        <section
            class="help-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="helpTitle"
        >
            <h2 id="helpTitle">How to use DropZone:</h2>

            <div class="help-instructions">
                <p>1. Go to the Upload tab to add files or links.</p>
                <p>2. Select the files or enter the links you want to share, then submit them.</p>
                <p>3. Go to the Shared tab to view and download files or open shared links.</p>
                <p>4. Select Leave Session when you're done.</p>
            </div>

            <div class="help-actions">
                <button type="button" class="help-ok-button" id="closeHelp">
                    OK
                </button>
            </div>
        </section>
    `;

    document.body.appendChild(helpOverlay);

    const helpButtons = document.querySelectorAll(".help-button");
    const closeHelpButton = document.getElementById("closeHelp");

    function openHelp() {
        helpOverlay.classList.add("is-open");
        helpOverlay.setAttribute("aria-hidden", "false");
    }

    function closeHelp() {
        helpOverlay.classList.remove("is-open");
        helpOverlay.setAttribute("aria-hidden", "true");
    }

    helpButtons.forEach(button => {
        button.addEventListener("click", openHelp);
    });

    closeHelpButton.addEventListener("click", closeHelp);

    helpOverlay.addEventListener("click", event => {
        if (event.target === helpOverlay) {
            closeHelp();
        }
    });
    const hamburgerButton = document.querySelector(".hamburger-button");
    const closeButton = document.querySelector(".drawer-close");
    const drawer = document.querySelector(".mobile-drawer");
    const drawerOverlay = document.querySelector(".drawer-overlay");

    const leaveButtons = document.querySelectorAll("[data-leave-session]");
    const confirmationOverlay = document.getElementById("leaveConfirmation");
    const confirmLeaveButton = document.getElementById("confirmLeave");
    const cancelLeaveButton = document.getElementById("cancelLeave");

    let previousFocus = null;

    function closeDrawer() {
        drawer?.classList.remove("is-open");
        drawerOverlay?.classList.remove("is-open");
        document.body.classList.remove("drawer-open");

        hamburgerButton?.setAttribute("aria-expanded", "false");
    }

    function openDrawer() {
        if (!drawer || !drawerOverlay || !hamburgerButton) return;

        drawer.classList.add("is-open");
        drawerOverlay.classList.add("is-open");
        document.body.classList.add("drawer-open");

        hamburgerButton.setAttribute("aria-expanded", "true");
    }

    function openConfirmation() {
        if (!confirmationOverlay || !cancelLeaveButton) return;

        previousFocus = document.activeElement;

        closeDrawer();

        confirmationOverlay.classList.add("is-open");
        confirmationOverlay.setAttribute("aria-hidden", "false");

        cancelLeaveButton.focus();
    }

    function closeConfirmation() {
        if (!confirmationOverlay) return;

        confirmationOverlay.classList.remove("is-open");
        confirmationOverlay.setAttribute("aria-hidden", "true");

        if (previousFocus) {
            previousFocus.focus();
        }
    }

    hamburgerButton?.addEventListener("click", openDrawer);
    closeButton?.addEventListener("click", closeDrawer);
    drawerOverlay?.addEventListener("click", closeDrawer);

    leaveButtons.forEach(button => {
        button.addEventListener("click", openConfirmation);
    });

    cancelLeaveButton?.addEventListener("click", closeConfirmation);

    confirmationOverlay?.addEventListener("click", event => {
        if (event.target === confirmationOverlay) {
            closeConfirmation();
        }
    });

    confirmLeaveButton?.addEventListener("click", () => {
        DropZoneAPI.clearToken();
        window.location.href = "index.html";
    });

    document.addEventListener("keydown", event => {
        if (event.key !== "Escape") return;

        if (confirmationOverlay?.classList.contains("is-open")) {
            closeConfirmation();
        } else {
            closeDrawer();
        }
    });
}


/* SHARED FUNCTIONS */

window.DropZoneCommon = {
    formatFileSize,
    formatUploadDate,
    getFileCategory,
    getFileExtension,
    createFileTypeIcon,
    setupSharedNavigation
};

/* INITIALIZE SHARED NAVIGATION */

setupSharedNavigation();