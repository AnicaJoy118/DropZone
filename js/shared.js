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

    if (previousFocus) {
        previousFocus.focus();
    }
}

leaveButtons.forEach(button => {
    button.addEventListener("click", openConfirmation);
});

cancelLeaveButton.addEventListener("click", closeConfirmation);

confirmationOverlay.addEventListener("click", function(event) {
    if (event.target === confirmationOverlay) {
        closeConfirmation();
    }
});

confirmLeaveButton.addEventListener("click", function() {
    window.location.href = "index.html";
});


/* Keyboard Controls */

document.addEventListener("keydown", function(event) {
    if (event.key === "Escape") {

        if (confirmationOverlay.classList.contains("is-open")) {
            closeConfirmation();
        } else {
            closeDrawer();
        }
    }
});

/* Files and Links Tabs */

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
    button.addEventListener("click", () => selectTab(button.dataset.tab));
});
