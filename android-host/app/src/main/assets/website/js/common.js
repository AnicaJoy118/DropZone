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

    return date.toLocaleString();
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
