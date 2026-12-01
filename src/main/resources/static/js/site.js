document.addEventListener("click", (event) => {
    const toggle = event.target.closest("[data-password-toggle]");
    if (toggle) {
        const input = document.getElementById(toggle.dataset.passwordToggle);
        if (input) {
            const showPassword = input.type === "password";
            input.type = showPassword ? "text" : "password";
            toggle.setAttribute("aria-label", showPassword ? "Hide password" : "Show password");
            toggle.textContent = showPassword ? "Hide" : "Show";
        }
    }

    const confirmation = event.target.closest("[data-confirm]");
    if (confirmation && !window.confirm(confirmation.dataset.confirm)) {
        event.preventDefault();
    }
});
