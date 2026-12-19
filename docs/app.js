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
      refBadge.textContent = entry.ref || "Update";

      var dateSpan = document.createElement("span");
      dateSpan.className = "tabular muted";
      dateSpan.textContent = entry.date || "";

      meta.appendChild(refBadge);
      if (entry.date) meta.appendChild(dateSpan);

      var msg = document.createElement("p");
      msg.className = "changelog-message";
      msg.textContent = entry.message || "Maintenance update";

      li.appendChild(meta);
      li.appendChild(msg);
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
      setText("version-badge", version + " · Latest");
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

      if (Array.isArray(info.changelog) && info.changelog.length > 0) {
        renderChangelog(info.changelog);
      }
    })
    .catch(function () {
      // Keep clean default static content when previewed before CI runs
    });
})();
