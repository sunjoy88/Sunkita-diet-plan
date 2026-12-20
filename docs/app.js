(function () {
  "use strict";

  var themeToggle = document.getElementById("theme-toggle");
  var copyBtn = document.getElementById("copy-checksum-btn");
  var currentSha = "";

  if (themeToggle) {
    themeToggle.addEventListener("click", function () {
      var root = document.documentElement;
      var next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
      root.setAttribute("data-theme", next);
      try {
        localStorage.setItem("sunkita-theme", next);
      } catch (e) {
        // Ignore storage errors in restricted contexts
      }
    });
  }

  if (copyBtn) {
    copyBtn.addEventListener("click", function () {
      if (!currentSha) {
        copyBtn.textContent = "N/A";
        setTimeout(function () { copyBtn.textContent = "Copy"; }, 1600);
        return;
      }
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(currentSha).then(function () {
          copyBtn.textContent = "Copied";
          setTimeout(function () { copyBtn.textContent = "Copy"; }, 1800);
        }).catch(function () {
          copyBtn.textContent = "Failed";
          setTimeout(function () { copyBtn.textContent = "Copy"; }, 1800);
        });
      } else {
        copyBtn.textContent = "Select text";
        setTimeout(function () { copyBtn.textContent = "Copy"; }, 1800);
      }
    });
  }

  function setText(id, value) {
    var el = document.getElementById(id);
    if (el && typeof value === "string" && value.length > 0) {
      el.textContent = value;
    }
  }

  function buildCategoryBlock(title, items) {
    if (!Array.isArray(items) || items.length === 0) return null;
    var block = document.createElement("div");
    block.className = "changelog-cat";

    var heading = document.createElement("h4");
    heading.textContent = title;
    block.appendChild(heading);

    var ul = document.createElement("ul");
    items.forEach(function (text) {
      var li = document.createElement("li");
      li.textContent = String(text);
      ul.appendChild(li);
    });
    block.appendChild(ul);
    return block;
  }

  function renderChangelog(entries) {
    var list = document.getElementById("changelog-list");
    if (!list || !Array.isArray(entries) || entries.length === 0) return;

    while (list.firstChild) {
      list.removeChild(list.firstChild);
    }

    entries.forEach(function (entry) {
      var li = document.createElement("li");
      li.className = "changelog-item";

      var meta = document.createElement("div");
      meta.className = "changelog-meta";

      var refBadge = document.createElement("span");
      refBadge.className = "pill pill-accent tabular";
      refBadge.textContent = entry.ref || (entry.version ? "v" + entry.version : "Release");
      meta.appendChild(refBadge);

      if (entry.versionCode) {
        var buildBadge = document.createElement("span");
        buildBadge.className = "pill pill-neutral tabular";
        buildBadge.textContent = "build " + entry.versionCode;
        meta.appendChild(buildBadge);
      }

      if (entry.date) {
        var dateSpan = document.createElement("span");
        dateSpan.className = "tabular muted";
        dateSpan.textContent = entry.date;
        meta.appendChild(dateSpan);
      }

      if (entry.commitSha) {
        var shaSpan = document.createElement("span");
        shaSpan.className = "mono muted";
        shaSpan.textContent = entry.commitSha;
        meta.appendChild(shaSpan);
      }

      var msg = document.createElement("p");
      msg.className = "changelog-message";
      msg.textContent = entry.summary || entry.message || "Maintenance update";

      li.appendChild(meta);
      li.appendChild(msg);

      if (entry.stats) {
        var stats = document.createElement("p");
        stats.className = "changelog-stats";
        stats.textContent = entry.stats;
        li.appendChild(stats);
      }

      if (entry.categories && typeof entry.categories === "object") {
        var grid = document.createElement("div");
        grid.className = "changelog-categories";
        var featBlock = buildCategoryBlock("Features", entry.categories.features);
        var fixBlock = buildCategoryBlock("Fixes", entry.categories.fixes);
        var impBlock = buildCategoryBlock("Improvements", entry.categories.improvements);
        if (featBlock) grid.appendChild(featBlock);
        if (fixBlock) grid.appendChild(fixBlock);
        if (impBlock) grid.appendChild(impBlock);
        if (grid.childNodes.length > 0) {
          li.appendChild(grid);
        }
      }

      list.appendChild(li);
    });
  }

  fetch("./build-info.json", { cache: "no-store" })
    .then(function (res) {
      if (!res.ok) throw new Error("build-info unavailable");
      return res.json();
    })
    .then(function (info) {
      var version = info.versionName ? "v" + info.versionName : "Latest";
      var badgeText = info.versionCode ? version + " (build " + info.versionCode + ")" : version + " · Latest";
      setText("version-badge", badgeText);
      setText("card-version-title", (info.appName || "Sunkita") + " " + version);
      setText("meta-build-date", info.builtAtUtc || "Unknown");
      setText("meta-apk-size", info.apkSizeLabel || "—");
      setText("meta-commit-sha", info.commitSha || "—");

      if (info.apkSizeLabel) {
        setText("download-btn-label", "Download " + version + " APK (" + info.apkSizeLabel + ")");
      } else {
        setText("download-btn-label", "Download " + version + " APK");
      }

      if (info.apkUrl) {
        var dlBtn = document.getElementById("download-apk-btn");
        if (dlBtn) {
          dlBtn.setAttribute("href", info.apkUrl);
          if (info.apkFileName) dlBtn.setAttribute("download", info.apkFileName);
        }
        var footerDl = document.getElementById("repo-link");
        if (footerDl) {
          footerDl.setAttribute("href", info.apkUrl);
          if (info.apkFileName) footerDl.setAttribute("download", info.apkFileName);
        }
      }

      if (info.apkSha256) {
        currentSha = info.apkSha256;
        setText("meta-sha256", info.apkSha256);
      }

      if (info.builtAtUtc) {
        setText(
          "build-meta-line",
          "Android 7.0+ (API 24) · Universal APK · Updated " + info.builtAtUtc
        );
      }

      var releasesHref = "";
      if (typeof info.releasesPageUrl === "string" && info.releasesPageUrl.indexOf("https://") === 0) {
        releasesHref = info.releasesPageUrl;
      } else if (typeof info.repoUrl === "string" && info.repoUrl.indexOf("https://") === 0) {
        releasesHref = info.repoUrl.replace(/\/$/, "") + "/releases";
      }
      if (releasesHref) {
        ["header-releases-link", "footer-releases-link"].forEach(function (id) {
          var el = document.getElementById(id);
          if (el) {
            el.setAttribute("href", releasesHref);
            el.setAttribute("target", "_blank");
            el.setAttribute("rel", "noopener noreferrer");
          }
        });
      }

      if (Array.isArray(info.changelog) && info.changelog.length > 0) {
        renderChangelog(info.changelog);
      }
    })
    .catch(function () {
      // Keep clean default static content when previewed before CI runs
    });

  // Gracefully swap stylized mockups when real screenshots are uploaded
  var screenshotImages = document.querySelectorAll(".screenshot-img");
  screenshotImages.forEach(function (img) {
    var screen = img.closest(".device-screen");
    if (!screen) return;

    function markLoaded() {
      screen.classList.add("has-image");
      screen.classList.remove("image-missing");
    }

    function markMissing() {
      screen.classList.remove("has-image");
      screen.classList.add("image-missing");
    }

    if (img.complete) {
      if (img.naturalWidth > 0) {
        markLoaded();
      } else {
        markMissing();
      }
    } else {
      img.addEventListener("load", markLoaded);
      img.addEventListener("error", markMissing);
    }
  });

  // Gentle scroll reveal animations (respects reduced motion)
  var revealItems = document.querySelectorAll(".reveal");
  var reduceMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  if (reduceMotion || !("IntersectionObserver" in window)) {
    revealItems.forEach(function (el) { el.classList.add("is-visible"); });
  } else {
    var observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-visible");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12, rootMargin: "0px 0px -24px 0px" }
    );
    revealItems.forEach(function (el) { observer.observe(el); });
  }
})();
