(function () {
  "use strict";

  var root = document.documentElement;
  var storageKey = "dnevnik-theme";
  var themeToggle = document.querySelector(".theme-toggle");
  var reduceMotion =
    window.matchMedia &&
    window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  function currentTheme() {
    return root.getAttribute("data-theme") === "dark" ? "dark" : "light";
  }

  function updateThemeButton() {
    if (!themeToggle) {
      return;
    }
    var isDark = currentTheme() === "dark";
    themeToggle.setAttribute("aria-pressed", isDark ? "true" : "false");
    themeToggle.setAttribute(
      "aria-label",
      isDark ? "Включить светлую тему" : "Включить тёмную тему"
    );
  }

  function setTheme(theme, persist) {
    root.setAttribute("data-theme", theme);
    if (persist) {
      try {
        localStorage.setItem(storageKey, theme);
      } catch (error) {
        /* localStorage может быть недоступен */
      }
    }
    updateThemeButton();
  }

  if (!root.getAttribute("data-theme")) {
    var prefersDark =
      window.matchMedia &&
      window.matchMedia("(prefers-color-scheme: dark)").matches;
    setTheme(prefersDark ? "dark" : "light", false);
  } else {
    updateThemeButton();
  }

  if (themeToggle) {
    themeToggle.addEventListener("click", function () {
      themeToggle.classList.add("is-spinning");
      window.setTimeout(function () {
        themeToggle.classList.remove("is-spinning");
      }, 380);
      setTheme(currentTheme() === "dark" ? "light" : "dark", true);
    });
  }

  var menuButton = document.querySelector(".menu-toggle");
  var nav = document.getElementById("site-nav");

  function closeMenu() {
    if (!menuButton || !nav) {
      return;
    }
    nav.classList.remove("is-open");
    menuButton.setAttribute("aria-expanded", "false");
  }

  if (menuButton && nav) {
    menuButton.addEventListener("click", function () {
      var isOpen = nav.classList.toggle("is-open");
      menuButton.setAttribute("aria-expanded", isOpen ? "true" : "false");
    });

    nav.addEventListener("click", function (event) {
      if (event.target.closest("a")) {
        closeMenu();
      }
    });

    document.addEventListener("keydown", function (event) {
      if (event.key === "Escape") {
        closeMenu();
      }
    });

    window.addEventListener("resize", function () {
      if (window.innerWidth > 900) {
        closeMenu();
      }
    });
  }

  var header = document.querySelector(".site-header");

  function updateHeader() {
    if (!header) {
      return;
    }
    header.classList.toggle("is-scrolled", window.scrollY > 8);
  }

  updateHeader();
  window.addEventListener("scroll", updateHeader, { passive: true });

  function setupReveal() {
    if (reduceMotion || !("IntersectionObserver" in window)) {
      return;
    }

    root.classList.add("js");

    var groups = [
      [".section-head", 0],
      [".feature-grid .feature", 70],
      [".screens-strip .shot-card", 70],
      [".feature-row", 0],
      [".cta", 0],
      [".gallery figure", 60],
      [".release-card", 0],
      [".download-grid > div", 0],
      [".check-list", 0],
      [".steps .step", 60],
      [".faq", 0]
    ];

    var observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-visible");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12, rootMargin: "0px 0px -6% 0px" }
    );

    groups.forEach(function (group) {
      var items = document.querySelectorAll(group[0]);
      Array.prototype.forEach.call(items, function (element, index) {
        if (element.hasAttribute("data-reveal")) {
          return;
        }
        element.setAttribute("data-reveal", "");
        if (group[1]) {
          element.style.setProperty(
            "--reveal-delay",
            Math.min(index, 5) * group[1] + "ms"
          );
        }
        observer.observe(element);
      });
    });

    function revealPassed() {
      var viewport =
        window.innerHeight || document.documentElement.clientHeight;
      var pending = document.querySelectorAll(
        "[data-reveal]:not(.is-visible)"
      );
      Array.prototype.forEach.call(pending, function (element) {
        if (element.getBoundingClientRect().top < viewport * 0.92) {
          element.classList.add("is-visible");
          observer.unobserve(element);
        }
      });
    }

    window.addEventListener("scroll", revealPassed, { passive: true });
    window.addEventListener("resize", revealPassed);
    window.setTimeout(revealPassed, 80);
  }

  try {
    setupReveal();
  } catch (error) {
    root.classList.remove("js");
  }

  var images = document.querySelectorAll("img");
  for (var i = 0; i < images.length; i += 1) {
    var image = images[i];
    if (!image.hasAttribute("loading") && !image.closest(".hero")) {
      image.setAttribute("loading", "lazy");
    }
    if (!image.hasAttribute("decoding")) {
      image.setAttribute("decoding", "async");
    }
  }
})();
