
/* Mobile Drawer */
const hamburgerButton = document.querySelector(".hamburger-button");
const closeButton = document.querySelector(".drawer-close");
const drawer = document.querySelector(".mobile-drawer");
const drawerOverlay = document.querySelector(".drawer-overlay");

function openDrawer() {
    drawer.classList.add("is-open");
    drawerOverlay.classList.add("is-open");
    document.body.classList.add("drawer-open");
    hamburgerButton.setAttribute("aria-expanded", "true");
}

function closeDrawer() {
    drawer.classList.remove("is-open");
    drawerOverlay.classList.remove("is-open");
    document.body.classList.remove("drawer-open");
    hamburgerButton.setAttribute("aria-expanded", "false");
}

hamburgerButton.addEventListener("click", openDrawer);
closeButton.addEventListener("click", closeDrawer);
drawerOverlay.addEventListener("click", closeDrawer);


/* Leave Session Confirmation */
const leaveButtons = document.querySelectorAll("[data-leave-session]");
const confirmationOverlay = document.getElementById("leaveConfirmation");
const confirmLeaveButton = document.getElementById("confirmLeave");
const cancelLeaveButton = document.getElementById("cancelLeave");
let previousFocus = null;

function openConfirmation() {
    previousFocus = document.activeElement;
    closeDrawer();
    confirmationOverlay.classList.add("is-open");
    confirmationOverlay.setAttribute("aria-hidden", "false");
    cancelLeaveButton.focus();
}

function closeConfirmation() {
    confirmationOverlay.classList.remove("is-open");
    confirmationOverlay.setAttribute("aria-hidden", "true");

    if (previousFocus) previousFocus.focus();
}

leaveButtons.forEach(button => button.addEventListener("click", openConfirmation));
cancelLeaveButton.addEventListener("click", closeConfirmation);

confirmationOverlay.addEventListener("click", event => {
    if (event.target === confirmationOverlay) closeConfirmation();
});

confirmLeaveButton.addEventListener("click", () => {
    window.location.href = "index.html";
});


/* Upload Files and Upload Links Tabs */
const uploadTabButtons = document.querySelectorAll("[data-upload-tab]");
const uploadFilesPanel = document.getElementById("uploadFilesPanel");
const uploadLinksPanel = document.getElementById("uploadLinksPanel");

function selectUploadTab(selectedTab) {
    uploadTabButtons.forEach(button => {
        const isActive = button.dataset.uploadTab === selectedTab;

        button.classList.toggle("active", isActive);
        button.setAttribute("aria-selected", String(isActive));

        const icon = button.querySelector(".tab-icon");

        if (icon) {
            const iconName = button.dataset.uploadTab === "files" ? "files" : "link";
            icon.src = `assets/icon/icon_${iconName}_${isActive ? "on" : "off"}.png`;
        }
    });

    uploadFilesPanel.hidden = selectedTab !== "files";
    uploadLinksPanel.hidden = selectedTab !== "links";
}

uploadTabButtons.forEach(button => {
    button.addEventListener("click", () => selectUploadTab(button.dataset.uploadTab));
});


/* Update Upload Section Visibility */
function updateUploadSections() {
    const sections = [
        {
            element: document.querySelector('#uploadFilesPanel .upload-list-section[aria-label="Uploading files"]'),
            selector: ".upload-file-card:not(.upload-file-card-uploaded)",
            label: "Uploading"
        },
        {
            element: document.querySelector("#uploadFilesPanel .uploaded-section"),
            selector: ".upload-file-card-uploaded",
            label: "Uploaded"
        },
        {
            element: document.querySelector("#uploadLinksPanel .uploaded-links-section"),
            selector: ".upload-link-card",
            label: "Uploaded"
        }
    ];

    sections.forEach(section => {
        if (!section.element) return;

        const count = section.element.querySelectorAll(section.selector).length;
        const heading = section.element.querySelector("h2");

        if (heading) {
            heading.textContent = `${section.label} (${count})`;
        }

        section.element.hidden = count === 0;
    });
}

updateUploadSections();


/* File Selection Preview Popup */
const filePicker = document.getElementById("filePicker");
const chooseFilesButton = document.getElementById("chooseFilesButton");
const dropzone = document.querySelector(".dropzone-box");
const previewOverlay = document.getElementById("filePreviewOverlay");
const previewList = document.getElementById("filePreviewList");
const closePreviewButton = document.getElementById("closeFilePreview");
const cancelPreviewButton = document.getElementById("cancelFilePreview");
const addMoreFilesButton = document.getElementById("addMoreFilesButton");
const confirmUploadButton = document.getElementById("confirmUploadButton");

const uploadingSection = document.querySelector(
    '#uploadFilesPanel .upload-list-section[aria-label="Uploading files"]'
);

let selectedFiles = [];
let previewFocus = null;
let previewObjectUrls = [];

function formatFileSize(bytes) {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;

    return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`;
}

function getFileExtension(fileName) {
    const parts = fileName.split(".");
    return parts.length > 1 ? parts.pop().toUpperCase() : "FILE";
}

function getFileTypeLabel(file) {
    if (file.type.startsWith("image/")) return "Image";
    if (file.type.startsWith("video/")) return "Video";
    if (file.type.startsWith("audio/")) return "Audio";
    if (file.type.includes("pdf") || file.name.toLowerCase().endsWith(".pdf")) return "PDF";
    if (file.type.includes("word") || /\.(doc|docx)$/i.test(file.name)) return "Document";
    if (file.type.includes("sheet") || /\.(xls|xlsx|csv)$/i.test(file.name)) return "Spreadsheet";
    if (file.type.includes("zip") || /\.(zip|rar|7z)$/i.test(file.name)) return "Archive";

    return "File";
}

function makeFileIcon(file) {
    const type = getFileTypeLabel(file);
    const icon = document.createElement("div");
    icon.className = `file-type-icon ${type.toLowerCase()}-file-icon`;
    icon.setAttribute("aria-hidden", "true");

    const label = document.createElement("span");
    label.textContent = type === "Document" ? "DOC" :
        type === "Spreadsheet" ? "XLS" :
        type === "Archive" ? "ZIP" :
        type.toUpperCase();

    icon.append(label);
    return icon;
}

function openFilePreview() {
    if (selectedFiles.length === 0) return;

    previewFocus = document.activeElement;
    renderFilePreviews();

    previewOverlay.classList.add("is-open");
    previewOverlay.setAttribute("aria-hidden", "false");
    document.body.classList.add("file-preview-open");
    closePreviewButton.focus();
}

function closeFilePreview() {
    previewOverlay.classList.remove("is-open");
    previewOverlay.setAttribute("aria-hidden", "true");
    document.body.classList.remove("file-preview-open");

    if (previewFocus) previewFocus.focus();
}

/* Cancel File Selection */
function cancelFileSelection() {
    selectedFiles = [];
    filePicker.value = "";

    renderFilePreviews();
    resetDropzone();

    closeFilePreview();
}

function renderFilePreviews() {
    previewObjectUrls.forEach(url => URL.revokeObjectURL(url));
    previewObjectUrls = [];
    previewList.replaceChildren();

    selectedFiles.forEach((file, index) => {
        const card = document.createElement("article");
        card.className = "file-preview-card";

        const thumbnail = document.createElement("div");
        thumbnail.className = "file-preview-thumbnail";

        if (file.type.startsWith("image/")) {
            const image = document.createElement("img");
            const imageUrl = URL.createObjectURL(file);
            previewObjectUrls.push(imageUrl);
            image.src = imageUrl;
            image.alt = `Preview of ${file.name}`;
            thumbnail.append(image);
        } else {
            thumbnail.append(makeFileIcon(file));
        }

        const details = document.createElement("div");
        details.className = "file-preview-details";

        const name = document.createElement("h3");
        name.textContent = file.name;

        const metadata = document.createElement("p");
        metadata.textContent = `${formatFileSize(file.size)} · ${getFileExtension(file.name)}`;

        details.append(name, metadata);

        const removeButton = document.createElement("button");
        removeButton.type = "button";
        removeButton.className = "remove-item-button";
        removeButton.setAttribute("aria-label", `Remove ${file.name}`);
        removeButton.innerHTML = `
            <svg viewBox="0 0 24 24" fill="none"
                 stroke="currentColor" stroke-width="3"
                 stroke-linecap="round" aria-hidden="true">
                <path d="M6 6l12 12M18 6L6 18"></path>
            </svg>
        `;

        removeButton.addEventListener("click", () => {
            selectedFiles.splice(index, 1);
            renderFilePreviews();
        });

        card.append(thumbnail, details, removeButton);
        previewList.append(card);
    });

    confirmUploadButton.disabled = selectedFiles.length === 0;
    confirmUploadButton.textContent = selectedFiles.length > 0
        ? `Upload Files (${selectedFiles.length})`
        : "Upload Files";
}

function addSelectedFiles(files) {
    const incomingFiles = Array.from(files);

    incomingFiles.forEach(file => {
        const alreadySelected = selectedFiles.some(existingFile =>
            existingFile.name === file.name &&
            existingFile.size === file.size &&
            existingFile.lastModified === file.lastModified
        );

        if (!alreadySelected) selectedFiles.push(file);
    });

    filePicker.value = "";

    if (selectedFiles.length > 0) {
        updateDropzoneSelection();
        openFilePreview();
    }
}

/* Update Main Dropzone Selection Status */
function updateDropzoneSelection() {
    if (selectedFiles.length === 0) {
        resetDropzone();
        return;
    }

    const heading = dropzone.querySelector("h2");
    const description = dropzone.querySelector("p");

    heading.textContent = selectedFiles.length === 1
        ? "1 file selected"
        : `${selectedFiles.length} files selected`;

    description.textContent = selectedFiles.map(file => file.name).join(", ");
}

/* Reset Main Dropzone */
function resetDropzone() {
    dropzone.querySelector("h2").textContent = "Drag and drop files here";
    dropzone.querySelector("p").textContent = "or";
}

function createUploadingCard(file) {
    const card = document.createElement("article");
    card.className = "upload-file-card";
    card._originalFile = file;

    const thumbnail = document.createElement("div");
    thumbnail.className = "sample-file-thumbnail";

    if (file.type.startsWith("image/")) {
        thumbnail.classList.add("image-thumbnail");

        const image = document.createElement("img");
        image.src = URL.createObjectURL(file);
        image.alt = "";
        thumbnail.append(image);
    } else if (file.type.startsWith("video/")) {
        thumbnail.classList.add("video-thumbnail");

        const play = document.createElement("span");
        play.className = "video-play";
        play.textContent = "▶";
        thumbnail.append(play);
    } else if (file.name.toLowerCase().endsWith(".pdf")) {
        thumbnail.classList.add("pdf-thumbnail");
        thumbnail.append(document.createElement("span"));
    } else {
        thumbnail.classList.add("generic-thumbnail");
        const extension = document.createElement("span");
        extension.textContent = getFileExtension(file.name).slice(0, 4);
        thumbnail.append(extension);
    }

    const info = document.createElement("div");
    info.className = "upload-file-info";

    const heading = document.createElement("h3");
    heading.textContent = file.name;

    const progressRow = document.createElement("div");
    progressRow.className = "upload-progress-row";

    const size = document.createElement("span");
    size.textContent = formatFileSize(file.size);

    const progressTrack = document.createElement("div");
    progressTrack.className = "progress-track";

    const progress = document.createElement("span");
    progress.style.width = "0%";
    progressTrack.append(progress);

    const progressValue = document.createElement("span");
    progressValue.className = "progress-value";
    progressValue.textContent = "0%";

    progressRow.append(size, progressTrack, progressValue);
    info.append(heading, progressRow);

    const removeButton = document.createElement("button");
    removeButton.type = "button";
    removeButton.className = "remove-item-button";
    removeButton.setAttribute("aria-label", `Remove ${file.name}`);
    removeButton.innerHTML = `
        <svg viewBox="0 0 24 24" fill="none"
             stroke="currentColor" stroke-width="3"
             stroke-linecap="round" aria-hidden="true">
            <path d="M6 6l12 12M18 6L6 18"></path>
        </svg>
    `;

    removeButton.addEventListener("click", () => {
        card.remove();
        updateUploadSections();
    });

    card.append(thumbnail, info, removeButton);
    return card;
}

/* File Selection Buttons */

/* Reopen existing selection or choose new files */
chooseFilesButton.addEventListener("click", () => {
    if (selectedFiles.length > 0) {
        openFilePreview();
    } else {
        filePicker.click();
    }
});

/* Add More Files */
addMoreFilesButton.addEventListener("click", () => filePicker.click());

/* Close: Preserve Selection */
closePreviewButton.addEventListener("click", closeFilePreview);

/* Cancel: Clear Pending Selection */
cancelPreviewButton.addEventListener("click", cancelFileSelection);

filePicker.addEventListener("change", () => {
    if (filePicker.files.length > 0) {
        addSelectedFiles(filePicker.files);
    }
});

dropzone.addEventListener("dragover", event => {
    event.preventDefault();
    dropzone.classList.add("dragover");
});

dropzone.addEventListener("dragleave", () => {
    dropzone.classList.remove("dragover");
});

dropzone.addEventListener("drop", event => {
    event.preventDefault();
    dropzone.classList.remove("dragover");

    if (event.dataTransfer.files.length > 0) {
        addSelectedFiles(event.dataTransfer.files);
    }
});

closePreviewButton.addEventListener("click", closeFilePreview);
cancelPreviewButton.addEventListener("click", closeFilePreview);

previewOverlay.addEventListener("click", event => {
    if (event.target === previewOverlay) closeFilePreview();
});


/* Upload Selected Files to Backend */
const uploadedSection = document.querySelector(
    "#uploadFilesPanel .uploaded-section"
);

confirmUploadButton.addEventListener("click", () => {
    if (selectedFiles.length === 0) return;

    const filesToUpload = [...selectedFiles];
    const uploadCards = [];

    /* Create uploading cards */
    filesToUpload.forEach(file => {
        const card = createUploadingCard(file);
        uploadingSection.append(card);
        uploadCards.push(card);
    });

    updateUploadSections();

    /* Close preview and reset selection */
    selectedFiles = [];
    filePicker.value = "";

    renderFilePreviews();
    resetDropzone();
    closeFilePreview();

    /* Prepare files for backend */
    const formData = new FormData();

    filesToUpload.forEach(file => {
        formData.append("files", file);
    });

    /* Send files to backend */
    const xhr = new XMLHttpRequest();

    confirmUploadButton.disabled = true;

    xhr.open("POST", "http://localhost:3000/api/upload");

    /* Track actual upload progress */
    xhr.upload.addEventListener("progress", event => {
        if (!event.lengthComputable) return;

        const percentage = Math.round(
            (event.loaded / event.total) * 100
        );

        uploadCards.forEach(card => {
            const progressBar = card.querySelector(".progress-track span");
            const progressValue = card.querySelector(".progress-value");

            if (progressBar) {
                progressBar.style.width = `${percentage}%`;
            }

            if (progressValue) {
                progressValue.textContent = `${percentage}%`;
            }
        });
    });

    /* Successful upload */
    xhr.addEventListener("load", () => {
        confirmUploadButton.disabled = false;

        if (xhr.status >= 200 && xhr.status < 300) {
            const response = JSON.parse(xhr.responseText);

            uploadCards.forEach((card, index) => {
                const uploadedFile = response.files[index];

                card.classList.add("upload-file-card-uploaded");

                card.dataset.storedName = uploadedFile.storedName;

                /* Remove progress display */
                const progressRow = card.querySelector(".upload-progress-row");

                if (progressRow) {
                    progressRow.remove();
                }

                uploadedSection.append(card);
            });

            updateUploadSections();
        } else {
            handleUploadFailure(uploadCards, xhr.responseText);
        }
    });

    /* Network error */
    xhr.addEventListener("error", () => {
        confirmUploadButton.disabled = false;
        handleUploadFailure(uploadCards, "Could not connect to the backend.");
    });

    xhr.send(formData);
});

/* Handle Failed Uploads */
function handleUploadFailure(cards, errorMessage) {
    cards.forEach(card => card.remove());

    updateUploadSections();

    alert(`Upload failed: ${errorMessage}`);

    /* Restore selected files so they can be tried again */
    selectedFiles = cards.map(card => card._originalFile).filter(Boolean);
}

/* Link Form Preview Interaction */
const linkUrlInput = document.getElementById("linkUrl");
const linkTitleInput = document.getElementById("linkTitle");
const addLinkButton = document.getElementById("addLinkButton");

addLinkButton.addEventListener("click", () => {
    const url = linkUrlInput.value.trim();

    if (!url) {
        linkUrlInput.focus();
        return;
    }

    try {
        const parsedUrl = new URL(url);

        if (!["http:", "https:"].includes(parsedUrl.protocol)) {
            throw new Error("Invalid protocol");
        }

        const title = linkTitleInput.value.trim() || parsedUrl.hostname;
        const list = document.querySelector(".uploaded-links-section");

        const card = document.createElement("article");
        card.className = "upload-link-card";

        const icon = document.createElement("img");
        icon.src = "assets/icon/icon_link_off.png";
        icon.alt = "";
        icon.className = "upload-link-symbol";

        const info = document.createElement("div");
        info.className = "upload-link-info";

        const heading = document.createElement("h3");
        heading.textContent = title;

        const anchor = document.createElement("a");
        anchor.href = parsedUrl.href;
        anchor.target = "_blank";
        anchor.rel = "noopener noreferrer";
        anchor.textContent = parsedUrl.href;

        const open = document.createElement("a");
        open.className = "upload-link-open";
        open.href = parsedUrl.href;
        open.target = "_blank";
        open.rel = "noopener noreferrer";
        open.setAttribute("aria-label", `Open ${title}`);
        open.innerHTML = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M14 3h7v7"></path><path d="M10 14 21 3"></path><path d="M19 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6"></path></svg>';

        info.append(heading, anchor);

        const deleteButton = document.createElement("button");
        deleteButton.type = "button";
        deleteButton.className = "remove-item-button";
        deleteButton.setAttribute("aria-label", `Delete ${title}`);
        deleteButton.innerHTML = `
            <svg viewBox="0 0 24 24" fill="none"
                 stroke="currentColor" stroke-width="3"
                 stroke-linecap="round" aria-hidden="true">
                <path d="M6 6l12 12M18 6L6 18"></path>
            </svg>
        `;

        card.append(icon, info, open, deleteButton);
        list.append(card);

        updateUploadSections();
updateUploadedLinksCount();
        updateUploadSections();

        linkUrlInput.value = "";
        linkTitleInput.value = "";
    } catch (error) {
        linkUrlInput.focus();
        linkUrlInput.setCustomValidity("Please enter a valid URL beginning with http:// or https://");
        linkUrlInput.reportValidity();
        linkUrlInput.addEventListener("input", () => linkUrlInput.setCustomValidity(""), { once: true });
    }
});


/* Delete Uploaded Links */
const uploadedLinksSection = document.querySelector(".uploaded-links-section");

function updateUploadedLinksCount() {
    const links = uploadedLinksSection.querySelectorAll(".upload-link-card");
    const heading = uploadedLinksSection.querySelector("h2");

    heading.textContent = `Uploaded (${links.length})`;
    uploadedLinksSection.hidden = links.length === 0;
}

uploadedLinksSection.addEventListener("click", event => {
    const deleteButton = event.target.closest(".remove-item-button");

    if (!deleteButton) return;

    const card = deleteButton.closest(".upload-link-card");

    if (card) {
        card.remove();
        updateUploadedLinksCount();
        updateUploadSections();
    }
});

updateUploadedLinksCount();



/* Keyboard Support */
document.addEventListener("keydown", event => {
    if (event.key !== "Escape") return;

    if (previewOverlay.classList.contains("is-open")) {
        closeFilePreview();
    } else if (confirmationOverlay.classList.contains("is-open")) {
        closeConfirmation();
    } else {
        closeDrawer();
    }
});
