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


/* Move successful file to Uploaded */

function markFileAsUploaded(card, uploadedFile) {
    card.classList.add("upload-file-card-uploaded");

    card.dataset.fileId = uploadedFile.id;
    card.dataset.downloadUrl = uploadedFile.downloadUrl;

    const progressRow = card.querySelector(".upload-progress-row");

    if (progressRow) {
        progressRow.remove();
    }

    uploadedSection.append(card);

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
        const savedUrl = new URL(savedLink.url);
        const title = savedLink.title || savedUrl.hostname;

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

        uploadedLinksSection.append(card);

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

/* INITIALIZE */

updateUploadSections();
updateUploadedLinksCount();