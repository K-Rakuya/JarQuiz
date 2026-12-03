(function () {
    function toggleTheme() {
        var root = document.documentElement;
        root.classList.add('theme-animating');
        var next = root.dataset.theme === 'dark' ? 'light' : 'dark';
        root.dataset.theme = next;
        try {
            localStorage.setItem('jarquiz-theme', next);
        } catch (e) {
        }
        window.setTimeout(function () {
            root.classList.remove('theme-animating');
        }, 220);
    }

    document.addEventListener('DOMContentLoaded', function () {
        var btn = document.getElementById('themeToggle');
        if (btn) {
            btn.addEventListener('click', toggleTheme);
        }
    });
})();
