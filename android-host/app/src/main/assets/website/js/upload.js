/* UPLOAD FILES AND LINKS TABS */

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
            const iconName = button.dataset.uploadTab === "files"
                ? "files"
                : "link";

            icon.src = `assets/icon/icon_${iconName}_${isActive ? "on" : "off"}.png`;
        }
    });

    uploadFilesPanel.hidden = selectedTab !== "files";
    uploadLinksPanel.hidden = selectedTab !== "links";
}

uploadTabButtons.forEach(button => {
    button.addEventListener("click", () => {
        selectUploadTab(button.dataset.uploadTab);
    });
});


/* UPLOAD SECTION COUNTS AND VISIBILITY */

function updateUploadSections() {
    const sections = [
        {
            element: document.querySelector(
                '#uploadFilesPanel .upload-list-section[aria-label="Uploading files"]'
            ),
            selector: ".upload-file-card:not(.upload-file-card-uploaded)",
            label: "Uploading"
        },
        {
            element: document.querySelector(
                "#uploadFilesPanel .uploaded-section"
            ),
            selector: ".upload-file-card-uploaded",
            label: "Uploaded"
        },
        {
            element: document.querySelector(
                "#uploadLinksPanel .uploaded-links-section"
            ),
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


/* FILE SELECTION PREVIEW */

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

const uploadedSection = document.querySelector(
    "#uploadFilesPanel .uploaded-section"
);

let selectedFiles = [];
let previewFocus = null;
let previewObjectUrls = [];

const MAX_FILE_SIZE = 25 * 1024 * 1024;

/* SESSION UPLOAD HISTORY */

const UPLOADED_FILES_KEY = "dropzone_uploaded_files";
const UPLOADED_LINKS_KEY = "dropzone_uploaded_links";

function getUploadedIds(key) {
    try {
        const ids = JSON.parse(
            sessionStorage.getItem(key) || "[]"
        );

        return Array.isArray(ids) ? ids : [];
    } catch {
        return [];
    }
}

function rememberUploadedId(key, id) {
    if (!DropZoneAPI.getToken() || !id) return;

    const ids = getUploadedIds(key);

    if (!ids.includes(id)) {
        ids.push(id);
        sessionStorage.setItem(key, JSON.stringify(ids));
    }
}

/* Open preview popup */

function openFilePreview() {
    if (selectedFiles.length === 0) return;

    previewFocus = document.activeElement;

    renderFilePreviews();

    previewOverlay.classList.add("is-open");
    previewOverlay.setAttribute("aria-hidden", "false");

    document.body.classList.add("file-preview-open");

    closePreviewButton.focus();
}

/* Close preview popup */

function closeFilePreview() {
    previewOverlay.classList.remove("is-open");
    previewOverlay.setAttribute("aria-hidden", "true");

    document.body.classList.remove("file-preview-open");

    if (previewFocus) {
        previewFocus.focus();
    }
}

/* Cancel file selection */

function cancelFileSelection() {
    selectedFiles = [];
    filePicker.value = "";

    renderFilePreviews();
    resetDropzone();

    closeFilePreview();
}

/* Render selected file previews */

function renderFilePreviews() {
    previewObjectUrls.forEach(url => {
        URL.revokeObjectURL(url);
    });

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
            const category = DropZoneCommon.getFileCategory(file);

            thumbnail.append(
                DropZoneCommon.createFileTypeIcon(category)
            );
        }

        const details = document.createElement("div");
        details.className = "file-preview-details";

        const name = document.createElement("h3");
        name.textContent = file.name;

        const metadata = document.createElement("p");
        metadata.textContent =
            `${DropZoneCommon.formatFileSize(file.size)} · ${DropZoneCommon.getFileExtension(file.name)}`;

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
            updateDropzoneSelection();
        });

        card.append(thumbnail, details, removeButton);
        previewList.append(card);
    });

    confirmUploadButton.disabled = selectedFiles.length === 0;

    confirmUploadButton.textContent = selectedFiles.length > 0
        ? `Upload Files (${selectedFiles.length})`
        : "Upload Files";
}


/* Add newly selected files */

function addSelectedFiles(files) {
    const incomingFiles = Array.from(files);

    incomingFiles.forEach(file => {
        const alreadySelected = selectedFiles.some(existingFile =>
            existingFile.name === file.name &&
            existingFile.size === file.size &&
            existingFile.lastModified === file.lastModified
        );

        if (!alreadySelected) {
            selectedFiles.push(file);
        }
    });

    filePicker.value = "";

    if (selectedFiles.length > 0) {
        updateDropzoneSelection();
        openFilePreview();
    }
}


/* Update dropzone selection status */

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

    description.textContent = selectedFiles
        .map(file => file.name)
        .join(", ");
}

/* Reset dropzone */

function resetDropzone() {
    dropzone.querySelector("h2").textContent = "Drag and drop files here";
    dropzone.querySelector("p").textContent = "or";
}


/* UPLOAD CARDS */

function createUploadingCard(file) {
    const card = document.createElement("article");
    card.className = "upload-file-card";

    card._originalFile = file;

    const thumbnail = document.createElement("div");
    thumbnail.className = "file-thumbnail";

const category = DropZoneCommon.getFileCategory(file);

    if (category === "image") {
        thumbnail.classList.add("image-thumbnail");

        const image = document.createElement("img");
        const imageUrl = URL.createObjectURL(file);

        card._objectUrl = imageUrl;

        image.src = imageUrl;
        image.alt = "";

        thumbnail.append(image);
    } else {
        thumbnail.append(
            DropZoneCommon.createFileTypeIcon(category)
        );
    }

    const info = document.createElement("div");
    info.className = "upload-file-info";

    const heading = document.createElement("h3");
    heading.textContent = file.name;

    const progressRow = document.createElement("div");
    progressRow.className = "upload-progress-row";

    const size = document.createElement("span");
    size.textContent = DropZoneCommon.formatFileSize(file.size);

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

    card.append(thumbnail, info);

    return card;
}

/* remove upload card and release its image url */

function removeUploadingCard(card) {
    if (card._objectUrl) {
        URL.revokeObjectURL(card._objectUrl);
        card._objectUrl = null;
    }

    card.remove();
}

/* Update upload progress */

function setCardProgress(card, percentage) {
    const progressBar = card.querySelector(".progress-track span");
    const progressValue = card.querySelector(".progress-value");

    if (progressBar) {
        progressBar.style.width = `${percentage}%`;
    }

    if (progressValue) {
        progressValue.textContent = `${percentage}%`;
    }
}

async function downloadUploadedFile(file, button) {
    const token = DropZoneAPI.getToken();

    if (!token) return;

    button.disabled = true;

    const label = button.querySelector("span");
    label.textContent = "Preparing...";

    try {
        const response = await fetch(
            `/api/files/${encodeURIComponent(file.id)}/download`,
            {
                headers: {
                    Authorization: `Bearer ${token}`
                },
                cache: "no-store"
            }
        );

        if (response.status === 401 || response.status === 409) {
            window.dispatchEvent(
                new Event("dropzone:session-expired")
            );
            DropZoneAPI.clearToken();
            return;
        }

        if (!response.ok) {
            throw new Error("Unable to download this file.");
        }

        label.textContent = "Downloading...";

        const blob = await response.blob();

        if (DropZoneAPI.getToken() !== token) return;

        const objectUrl = URL.createObjectURL(blob);

        const anchor = document.createElement("a");
        anchor.href = objectUrl;
        anchor.download = file.name;

        document.body.append(anchor);
        anchor.click();
        anchor.remove();

        setTimeout(() => {
            URL.revokeObjectURL(objectUrl);
        }, 1000);

    } catch (error) {
        if (DropZoneAPI.getToken()) {
            alert(error.message || "Download failed.");
        }
    } finally {
        button.disabled = false;
        label.textContent = "Download";
    }
}

function createUploadedFileCard(file, existingThumbnail = null) {
    const card = document.createElement("article");
    card.className = "upload-file-card upload-file-card-uploaded";
    card.dataset.fileId = file.id;
    card.dataset.downloadUrl = file.downloadUrl;

    const category = DropZoneCommon.getFileCategory(file);

    const thumbnail = existingThumbnail ||
        document.createElement("div");

    thumbnail.className = "file-thumbnail";

    if (!existingThumbnail) {
        thumbnail.append(
            DropZoneCommon.createFileTypeIcon(category)
        );

        if (category === "image") {
            loadUploadedThumbnail(file, thumbnail, card);
        }
    }

    if (category === "image") {
        thumbnail.classList.add("image-thumbnail");
    }

    const info = document.createElement("div");
    info.className = "upload-file-info";

    const heading = document.createElement("h3");
    heading.textContent = file.name;
    heading.title = file.name;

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
    info.append(heading, metadata);

    const actions = document.createElement("div");
    actions.className = "file-actions";

    const downloadButton = document.createElement("button");
    downloadButton.className = "download-button";
    downloadButton.type = "button";

    downloadButton.setAttribute(
        "aria-label",
        `Download ${file.name}`
    );

    downloadButton.innerHTML = `
        <svg viewBox="0 0 24 24" fill="none"
             stroke="currentColor" stroke-width="2"
             stroke-linecap="round" stroke-linejoin="round"
             aria-hidden="true">
            <path d="M12 3v12"></path>
            <path d="m7 10 5 5 5-5"></path>
            <path d="M4 17v3h16v-3"></path>
        </svg>
        <span>Download</span>
    `;

    downloadButton.addEventListener("click", () => {
        downloadUploadedFile(file, downloadButton);
    });

    actions.append(downloadButton);

    card.append(thumbnail, info, actions);

    return card;
}

async function loadUploadedThumbnail(file, thumbnail, card) {
    const token = DropZoneAPI.getToken();

    if (!token) return;

    try {
        const response = await fetch(
            `/api/files/${encodeURIComponent(file.id)}/download`,
            {
                headers: {
                    Authorization: `Bearer ${token}`
                }
            }
        );

        if (response.status === 401 || response.status === 409) {
            window.dispatchEvent(
                new Event("dropzone:session-expired")
            );
            DropZoneAPI.clearToken();
            return;
        }

        if (!response.ok) return;

        const blob = await response.blob();

        if (
            !card.isConnected ||
            DropZoneAPI.getToken() !== token
        ) {
            return;
        }

        const imageUrl = URL.createObjectURL(blob);
        card._objectUrl = imageUrl;

        const image = document.createElement("img");
        image.src = imageUrl;
        image.alt = `Preview of ${file.name}`;
        image.loading = "lazy";

        thumbnail.replaceChildren(image);

    } catch (error) {
        console.error("Unable to restore thumbnail:", error);
    }
}

/* Move successful file to Uploaded */
function markFileAsUploaded(card, uploadedFile) {
    rememberUploadedId(
        UPLOADED_FILES_KEY,
        uploadedFile.id
    );

    const thumbnail = card.querySelector(".file-thumbnail");

    const uploadedCard = createUploadedFileCard(
        uploadedFile,
        thumbnail
    );

    uploadedCard._objectUrl = card._objectUrl;
    card._objectUrl = null;

    card.remove();

    const heading = uploadedSection.querySelector("h2");

    if (heading) {
        heading.after(uploadedCard);
    } else {
        uploadedSection.prepend(uploadedCard);
    }

    updateUploadSections();
}

/* FILE UPLOAD REQUEST */

function uploadSingleFile(file, card) {
    return new Promise((resolve, reject) => {
        const token = DropZoneAPI.getToken();

        if (!token) {
            window.dispatchEvent(new Event("dropzone:session-expired"));

            reject(new Error("Your session has expired. Please join again."));
            return;
        }

        const formData = new FormData();

        formData.append("file", file);

        const xhr = new XMLHttpRequest();

        xhr.open("POST", "/api/upload");

        xhr.setRequestHeader(
            "Authorization",
            `Bearer ${token}`
        );

        /* Upload progress */

        xhr.upload.addEventListener("progress", event => {
            if (!event.lengthComputable) return;

            const percentage = Math.round(
                (event.loaded / event.total) * 100
            );

            setCardProgress(card, percentage);
        });

        /* Server response */

        xhr.addEventListener("load", () => {
            let response = null;

            try {
                response = xhr.responseText
                    ? JSON.parse(xhr.responseText)
                    : null;
            } catch {
                reject(new Error("The server returned an invalid response."));
                return;
            }

            if (
                xhr.status >= 200 &&
                xhr.status < 300 &&
                response?.success === true &&
                response.file
            ) {
                resolve(response.file);
                return;
            }

            if (xhr.status === 401 || xhr.status === 409) {
                window.dispatchEvent(new Event("dropzone:session-expired"));
                DropZoneAPI.clearToken();
            }

            const message = response?.message ||
                `Upload failed (${xhr.status}).`;

            const error = new Error(message);
            error.status = xhr.status;

            reject(error);
        });

        /* Connection error */

        xhr.addEventListener("error", () => {
            reject(new Error(
                "Could not connect to the host. Check your Wi-Fi connection."
            ));
        });

        xhr.addEventListener("abort", () => {
            reject(new Error("Upload was cancelled."));
        });

        xhr.send(formData);
    });
}

/* FILE SELECTION BUTTONS */

/* Reopen existing selection or choose files */

chooseFilesButton.addEventListener("click", () => {
    if (selectedFiles.length > 0) {
        openFilePreview();
    } else {
        filePicker.click();
    }
});

/* Add more files */

addMoreFilesButton.addEventListener("click", () => {
    filePicker.click();
});


/* Close preview but preserve selection */

closePreviewButton.addEventListener("click", closeFilePreview);


/* Cancel and clear selection */

cancelPreviewButton.addEventListener("click", cancelFileSelection);


/* File picker */

filePicker.addEventListener("change", () => {
    if (filePicker.files.length > 0) {
        addSelectedFiles(filePicker.files);
    }
});


/* Drag and drop */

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


/* Close preview when clicking outside */

previewOverlay.addEventListener("click", event => {
    if (event.target === previewOverlay) {
        closeFilePreview();
    }
});


/* SEQUENTIAL MULTIPLE FILE UPLOADS */

confirmUploadButton.addEventListener("click", async () => {
    if (
        selectedFiles.length === 0 ||
        confirmUploadButton.disabled
    ) {
        return;
    }

    const filesToUpload = [...selectedFiles];

    const oversizedFiles = filesToUpload.filter(file =>
        file.size > MAX_FILE_SIZE
    );

    const validFiles = filesToUpload.filter(file =>
        file.size <= MAX_FILE_SIZE
    );

    if (oversizedFiles.length > 0) {
        const names = oversizedFiles
            .map(file => file.name)
            .join("\n");

        alert(
            `These files exceed the 25 MB limit and cannot be uploaded:\n\n${names}`
        );
    }

    if (validFiles.length === 0) {
        return;
    }

    // Create all cards before starting the upload queue.
    const uploadQueue = validFiles.map(file => ({
        file,
        card: createUploadingCard(file)
    }));

    uploadQueue.forEach(({ card }) => {
        uploadingSection.append(card);
    });

    updateUploadSections();

    // Keep oversized files available for removal or retry.
    selectedFiles = oversizedFiles;

    filePicker.value = "";

    renderFilePreviews();
    updateDropzoneSelection();
    closeFilePreview();

    confirmUploadButton.disabled = true;

    const failedFiles = [...oversizedFiles];
    const failureMessages = [];

    // Upload one file at a time.
    for (const { file, card } of uploadQueue) {
        try {
            const uploadedFile = await uploadSingleFile(file, card);

            markFileAsUploaded(card, uploadedFile);

        } catch (error) {
            removeUploadingCard(card);

            failedFiles.push(file);

            failureMessages.push(
                `${file.name}: ${error.message}`
            );

            // Stop if the session has expired.
            if (
                error.status === 401 ||
                error.status === 409 ||
                !DropZoneAPI.getToken()
            ) {
                break;
            }
        }

        updateUploadSections();
    }

    if (!DropZoneAPI.getToken()) {
        uploadQueue.forEach(({ card }) => {
            if (!card.classList.contains("upload-file-card-uploaded")) {
                removeUploadingCard(card);
            }
        });

        updateUploadSections();
        return;
    }

    // Restore files that failed so the user can retry.
    selectedFiles = failedFiles;

    updateDropzoneSelection();
    renderFilePreviews();
    updateUploadSections();

    confirmUploadButton.disabled = selectedFiles.length === 0;

    confirmUploadButton.textContent = selectedFiles.length > 0
        ? `Retry ${selectedFiles.length} File${selectedFiles.length === 1 ? "" : "s"}`
        : "Upload Files";

    if (failureMessages.length > 0) {
        alert(
            `Some files could not be uploaded:\n\n${failureMessages.join("\n")}`
        );

        if (selectedFiles.length > 0) {
            openFilePreview();
        }
    }
});


/* UPLOAD LINKS FORM */

const linkUrlInput = document.getElementById("linkUrl");
const linkTitleInput = document.getElementById("linkTitle");
const addLinkButton = document.getElementById("addLinkButton");

const uploadedLinksSection = document.querySelector(
    ".uploaded-links-section"
);


/* Update uploaded links count */

function updateUploadedLinksCount() {
    const links = uploadedLinksSection.querySelectorAll(
        ".upload-link-card"
    );

    const heading = uploadedLinksSection.querySelector("h2");

    heading.textContent = `Uploaded (${links.length})`;
    uploadedLinksSection.hidden = links.length === 0;
}


/* Validate link URL */

function normalizeLinkUrl(input) {
    const value = input.trim();

    if (!value) return null;

    let fullUrl;

    if (/^https:\/\//i.test(value)) {
        fullUrl = "https://" + value.substring(8);
    } else if (/^http:\/\//i.test(value)) {
        fullUrl = "http://" + value.substring(7);
    } else if (value.includes("://")) {
        return null;
    } else {
        fullUrl = "https://" + value;
    }

    try {
        if (/[\s\\]/.test(fullUrl)) return null;

        const authority = fullUrl
            .split("://")[1]
            .split(/[/?#]/)[0];

        if (
            !authority ||
            authority.endsWith(":") ||
            authority.includes("@")
        ) {
            return null;
        }

        const parsedUrl = new URL(fullUrl);

        if (
            !["http:", "https:"].includes(parsedUrl.protocol) ||
            !parsedUrl.hostname ||
            parsedUrl.username ||
            parsedUrl.password ||
            parsedUrl.port === "0"
        ) {
            return null;
        }

        return fullUrl;

    } catch {
        return null;
    }
}

function createUploadedLinkCard(savedLink) {
    const savedUrl = new URL(savedLink.url);
    const title = savedLink.title || savedUrl.hostname;

    const card = document.createElement("article");
    card.className = "upload-link-card";
    card.dataset.linkId = savedLink.id;

    const icon = document.createElement("img");
    icon.src = "assets/icon/icon_link_off.png";
    icon.alt = "";
    icon.className = "upload-link-symbol";

    const info = document.createElement("div");
    info.className = "upload-link-info";

    const heading = document.createElement("h3");
    heading.textContent = title;

    const anchor = document.createElement("a");
    anchor.href = savedUrl.href;
    anchor.target = "_blank";
    anchor.rel = "noopener noreferrer";
    anchor.textContent = savedUrl.href;

    const open = document.createElement("a");
    open.className = "upload-link-open";
    open.href = savedUrl.href;
    open.target = "_blank";
    open.rel = "noopener noreferrer";
    open.setAttribute("aria-label", `Open ${title}`);

    open.innerHTML = `
        <svg viewBox="0 0 24 24" fill="none"
             stroke="currentColor" stroke-width="2.2"
             stroke-linecap="round" stroke-linejoin="round"
             aria-hidden="true">
            <path d="M14 3h7v7"></path>
            <path d="M10 14 21 3"></path>
            <path d="M19 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6"></path>
        </svg>
    `;

    info.append(heading, anchor);
    card.append(icon, info, open);

    return card;
}

/* Submit link to the backend */

linkUrlInput.addEventListener("input", () => {
    linkUrlInput.setCustomValidity("");
});

addLinkButton.addEventListener("click", async () => {
    const rawUrl = linkUrlInput.value.trim();
    const enteredTitle = linkTitleInput.value.trim();

    linkUrlInput.setCustomValidity("");

    if (!rawUrl) {
        linkUrlInput.setCustomValidity(
            "Please enter a URL."
        );

        linkUrlInput.focus();
        linkUrlInput.reportValidity();
        return;
    }

    const url = normalizeLinkUrl(rawUrl);

    if (!url) {
        linkUrlInput.setCustomValidity(
            "Please enter a valid HTTP or HTTPS URL."
        );

        linkUrlInput.focus();
        linkUrlInput.reportValidity();
        return;
    }

    // Prevent duplicate submissions and input changes.
    addLinkButton.disabled = true;
    linkUrlInput.readOnly = true;
    linkTitleInput.readOnly = true;

    try {
        const requestBody = { url };

        // Title is optional.
        if (enteredTitle) {
            requestBody.title = enteredTitle;
        }

        const result = await DropZoneAPI.request("/api/links", {
            method: "POST",
            body: JSON.stringify(requestBody)
        });

        if (!result || !result.success || !result.link) {
            throw new Error(
                result?.message || "The server returned an invalid response."
            );
        }

        // Use the link details returned by the backend.
        const savedLink = result.link;

        rememberUploadedId(UPLOADED_LINKS_KEY, savedLink.id);

        const newCard = createUploadedLinkCard(savedLink);
        const uploadedHeading = uploadedLinksSection.querySelector("h2");

        if (uploadedHeading) {
            uploadedHeading.after(newCard);
        } else {
            uploadedLinksSection.prepend(newCard);
        }

        updateUploadedLinksCount();
        updateUploadSections();

        // Clear inputs only after successful submission.
        linkUrlInput.value = "";
        linkTitleInput.value = "";

    } catch (error) {
        if (DropZoneAPI.getToken()) {
            alert(
                `Unable to share link: ${error.message || "Please try again."}`
            );
        }

    } finally {
        addLinkButton.disabled = false;
        linkUrlInput.readOnly = false;
        linkTitleInput.readOnly = false;
    }
});

/* close file preview with escape */

document.addEventListener("keydown", event => {
    if (event.key === "Escape" && previewOverlay.classList.contains("is-open")) {
        closeFilePreview();
    }
});

let isRestoringUploadedFiles = false;

async function restoreUploadedFiles() {
    const token = DropZoneAPI.getToken();

    if (!token || isRestoringUploadedFiles) return;

    const ids = getUploadedIds(UPLOADED_FILES_KEY);

    if (ids.length === 0) return;

    isRestoringUploadedFiles = true;

    try {
        const result = await DropZoneAPI.request("/api/files", {
            method: "GET",
            cache: "no-store"
        });

        if (DropZoneAPI.getToken() !== token) return;

        if (!result?.success || !Array.isArray(result.files)) {
            return;
        }

        const ownedFiles = result.files.filter(file =>
            ids.includes(file.id)
        );

        const currentIds = new Set(
            ownedFiles.map(file => file.id)
        );

        // Remove files that are no longer shared.
        uploadedSection
            .querySelectorAll(".upload-file-card-uploaded")
            .forEach(card => {
                if (
                    ids.includes(card.dataset.fileId) &&
                    !currentIds.has(card.dataset.fileId)
                ) {
                    removeUploadingCard(card);
                }
            });

        // Restore missing cards without duplicates.
        ownedFiles.forEach(file => {
            const exists = Array.from(
                uploadedSection.querySelectorAll(
                    ".upload-file-card-uploaded"
                )
            ).some(card => card.dataset.fileId === file.id);

            if (!exists) {
                uploadedSection.append(
                    createUploadedFileCard(file)
                );
            }
        });

        // Preserve newly uploaded IDs and remove obsolete ones.
        const latestIds = getUploadedIds(UPLOADED_FILES_KEY);

        sessionStorage.setItem(
            UPLOADED_FILES_KEY,
            JSON.stringify(
                latestIds.filter(id =>
                    !ids.includes(id) || currentIds.has(id)
                )
            )
        );

        updateUploadSections();

    } catch (error) {
        console.error("Unable to restore uploaded files:", error);
    } finally {
        isRestoringUploadedFiles = false;
    }
}

let isRestoringUploadedLinks = false;

async function restoreUploadedLinks() {
    const token = DropZoneAPI.getToken();

    if (!token || isRestoringUploadedLinks) return;

    const ids = getUploadedIds(UPLOADED_LINKS_KEY);

    if (ids.length === 0) return;

    isRestoringUploadedLinks = true;

    try {
        const result = await DropZoneAPI.request("/api/links", {
            method: "GET",
            cache: "no-store"
        });

        if (DropZoneAPI.getToken() !== token) return;

        if (!result?.success || !Array.isArray(result.links)) {
            return;
        }

        const ownedLinks = result.links.filter(link =>
            ids.includes(link.id)
        );

        const currentIds = new Set(
            ownedLinks.map(link => link.id)
        );

        // Remove cards that are no longer shared.
        uploadedLinksSection
            .querySelectorAll(".upload-link-card")
            .forEach(card => {
                if (
                    ids.includes(card.dataset.linkId) &&
                    !currentIds.has(card.dataset.linkId)
                ) {
                    card.remove();
                }
            });

        // Restore missing cards without creating duplicates.
        ownedLinks.forEach(link => {
            const exists = Array.from(
                uploadedLinksSection.querySelectorAll(".upload-link-card")
            ).some(card => card.dataset.linkId === link.id);

            if (!exists) {
                uploadedLinksSection.append(
                    createUploadedLinkCard(link)
                );
            }
        });

        // Keep newly submitted links and remove obsolete IDs.
        const latestIds = getUploadedIds(UPLOADED_LINKS_KEY);

        sessionStorage.setItem(
            UPLOADED_LINKS_KEY,
            JSON.stringify(
                latestIds.filter(id =>
                    !ids.includes(id) || currentIds.has(id)
                )
            )
        );

        updateUploadSections();

    } catch (error) {
        console.error("Unable to restore uploaded links:", error);
    } finally {
        isRestoringUploadedLinks = false;
    }
}

/* INITIALIZE */

updateUploadSections();
updateUploadedLinksCount();

restoreUploadedFiles();
restoreUploadedLinks();

window.addEventListener("pageshow", () => {
    restoreUploadedFiles();
    restoreUploadedLinks();
});

setInterval(() => {
    if (
        document.visibilityState === "visible" &&
        DropZoneAPI.getToken()
    ) {
        restoreUploadedFiles();
        restoreUploadedLinks();
    }
}, 5000);