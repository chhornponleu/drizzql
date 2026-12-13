(function () {
  "use strict";

  var baseUrl = document.body.dataset.baseurl || "";
  var navToggle = document.querySelector(".nav-toggle");
  var searchDialog = document.querySelector("[data-search-dialog]");
  var searchInput = document.querySelector("[data-search-input]");
  var searchResults = document.querySelector("[data-search-results]");
  var searchStatus = document.querySelector("[data-search-status]");
  var pagefindPromise;
  var activeSearchIndex = -1;
  var searchTimer;

  function isMac() {
    return /Mac|iPhone|iPad/.test(navigator.platform);
  }

  document.querySelectorAll(".kbd-mod").forEach(function (element) {
    element.textContent = isMac() ? "⌘" : "Ctrl+";
  });

  document.querySelectorAll("[data-theme-select]").forEach(function (select) {
    var current = document.documentElement.dataset.themeChoice || "system";
    select.value = current;
    select.addEventListener("change", function () {
      var choice = select.value;
      var dark = choice === "dark" ||
        (choice === "system" &&
          window.matchMedia("(prefers-color-scheme: dark)").matches);
      document.documentElement.dataset.theme = dark ? "dark" : "light";
      document.documentElement.dataset.themeChoice = choice;
      try {
        localStorage.setItem("drizzql-theme", choice);
      } catch (ignored) {}
    });
  });

  if (navToggle) {
    navToggle.addEventListener("click", function () {
      var open = document.body.classList.toggle("is-nav-open");
      navToggle.setAttribute("aria-expanded", String(open));
      navToggle.setAttribute(
        "aria-label",
        open ? "Close documentation menu" : "Open documentation menu"
      );
    });

    document.addEventListener("click", function (event) {
      if (
        document.body.classList.contains("is-nav-open") &&
        !event.target.closest("#docs-sidebar") &&
        !event.target.closest(".nav-toggle")
      ) {
        document.body.classList.remove("is-nav-open");
        navToggle.setAttribute("aria-expanded", "false");
      }
    });
  }

  function makeHeadingId(heading, index) {
    if (heading.id) return heading.id;
    var text = heading.textContent.trim().toLowerCase()
      .replace(/[^a-z0-9\s-]/g, "")
      .replace(/\s+/g, "-")
      .replace(/-+/g, "-");
    heading.id = (text || "section") + "-" + index;
    return heading.id;
  }

  function buildToc(container) {
    if (!container) return;
    var headings = Array.prototype.slice.call(
      document.querySelectorAll(".docs-content h2, .docs-content h3")
    );
    container.textContent = "";
    var list = document.createElement("div");
    headings.forEach(function (heading, index) {
      var id = makeHeadingId(heading, index);
      var link = document.createElement("a");
      link.href = "#" + id;
      link.textContent = heading.textContent.replace(/#$/, "").trim();
      link.dataset.level = heading.tagName === "H3" ? "3" : "2";
      list.appendChild(link);
    });
    container.appendChild(list);

    if (typeof IntersectionObserver === "undefined" || !headings.length) return;
    var links = Array.prototype.slice.call(container.querySelectorAll("a"));
    var observer = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (!entry.isIntersecting) return;
        links.forEach(function (link) {
          link.classList.toggle("is-active", link.hash === "#" + entry.target.id);
        });
      });
    }, { rootMargin: "-84px 0px -72% 0px", threshold: 0 });
    headings.forEach(function (heading) { observer.observe(heading); });
  }

  buildToc(document.querySelector("[data-toc]"));
  buildToc(document.querySelector("[data-mobile-toc]"));

  var tocToggle = document.querySelector("[data-toc-toggle]");
  var mobileToc = document.querySelector("[data-mobile-toc]");
  if (tocToggle && mobileToc) {
    tocToggle.addEventListener("click", function () {
      var open = tocToggle.getAttribute("aria-expanded") !== "true";
      tocToggle.setAttribute("aria-expanded", String(open));
      mobileToc.hidden = !open;
    });
    mobileToc.addEventListener("click", function (event) {
      if (event.target.closest("a")) {
        mobileToc.hidden = true;
        tocToggle.setAttribute("aria-expanded", "false");
      }
    });
  }

  document.querySelectorAll("pre > code").forEach(function (code) {
    var pre = code.parentElement;
    var button = document.createElement("button");
    button.type = "button";
    button.className = "code-copy";
    button.textContent = "Copy";
    button.setAttribute("aria-label", "Copy code");
    button.addEventListener("click", async function () {
      try {
        await navigator.clipboard.writeText(code.textContent);
      } catch (ignored) {
        var range = document.createRange();
        range.selectNodeContents(code);
        var selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
        document.execCommand("copy");
        selection.removeAllRanges();
      }
      button.textContent = "Copied";
      button.setAttribute("aria-label", "Code copied");
      window.setTimeout(function () {
        button.textContent = "Copy";
        button.setAttribute("aria-label", "Copy code");
      }, 1500);
    });
    pre.appendChild(button);
  });

  document.querySelectorAll("[data-code-tabs]").forEach(function (group) {
    var tabs = Array.prototype.slice.call(group.querySelectorAll('[role="tab"]'));
    var panels = Array.prototype.slice.call(
      group.querySelectorAll('[role="tabpanel"]')
    );
    function activate(tab, moveFocus) {
      tabs.forEach(function (candidate) {
        var selected = candidate === tab;
        candidate.setAttribute("aria-selected", String(selected));
        candidate.tabIndex = selected ? 0 : -1;
        var panel = document.getElementById(candidate.getAttribute("aria-controls"));
        if (panel) panel.hidden = !selected;
      });
      if (moveFocus) tab.focus();
      var key = group.dataset.tabsKey;
      if (key) {
        try { localStorage.setItem("drizzql-tabs-" + key, tab.dataset.tab); }
        catch (ignored) {}
      }
    }
    tabs.forEach(function (tab, index) {
      tab.addEventListener("click", function () { activate(tab, false); });
      tab.addEventListener("keydown", function (event) {
        if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
        event.preventDefault();
        var direction = event.key === "ArrowRight" ? 1 : -1;
        activate(tabs[(index + direction + tabs.length) % tabs.length], true);
      });
    });
    var key = group.dataset.tabsKey;
    var saved = null;
    if (key) {
      try { saved = localStorage.getItem("drizzql-tabs-" + key); }
      catch (ignored) {}
    }
    var initial = tabs.find(function (tab) { return tab.dataset.tab === saved; }) ||
      tabs.find(function (tab) { return tab.getAttribute("aria-selected") === "true"; }) ||
      tabs[0];
    if (initial) activate(initial, false);
    panels.forEach(function (panel) {
      panel.setAttribute("tabindex", "0");
    });
  });

  function pagefind() {
    if (!pagefindPromise) {
      var url = (baseUrl.replace(/\/$/, "") || "") + "/pagefind/pagefind.js";
      pagefindPromise = import(url).then(function (module) {
        if (module && module.init) return module.init().then(function () { return module; });
        return module;
      });
    }
    return pagefindPromise;
  }

  function setActiveResult(index) {
    var links = Array.prototype.slice.call(
      searchResults.querySelectorAll("a")
    );
    if (!links.length) return;
    activeSearchIndex = (index + links.length) % links.length;
    links.forEach(function (link, linkIndex) {
      link.classList.toggle("is-active", linkIndex === activeSearchIndex);
    });
    links[activeSearchIndex].scrollIntoView({ block: "nearest" });
  }

  function openSearch() {
    if (!searchDialog) return;
    if (typeof searchDialog.showModal === "function") {
      searchDialog.showModal();
    } else {
      searchDialog.setAttribute("open", "");
    }
    activeSearchIndex = -1;
    window.setTimeout(function () { searchInput.focus(); }, 0);
  }

  function closeSearch() {
    if (!searchDialog) return;
    if (typeof searchDialog.close === "function") {
      searchDialog.close();
    } else {
      searchDialog.removeAttribute("open");
    }
  }

  document.querySelectorAll("[data-search-open]").forEach(function (button) {
    button.addEventListener("click", openSearch);
  });
  document.querySelectorAll("[data-search-close]").forEach(function (button) {
    button.addEventListener("click", closeSearch);
  });
  if (searchDialog) {
    searchDialog.addEventListener("click", function (event) {
      if (event.target === searchDialog) closeSearch();
    });
  }

  document.addEventListener("keydown", function (event) {
    if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
      event.preventDefault();
      openSearch();
    }
    if (event.key === "Escape") closeSearch();
    if (!searchDialog || !searchDialog.open) return;
    if (event.key === "ArrowDown") {
      event.preventDefault();
      setActiveResult(activeSearchIndex + 1);
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setActiveResult(activeSearchIndex - 1);
    } else if (event.key === "Enter" && activeSearchIndex >= 0) {
      var active = searchResults.querySelector("a.is-active");
      if (active) {
        event.preventDefault();
        window.location.assign(active.href);
      }
    }
  });

  async function runSearch(query) {
    activeSearchIndex = -1;
    searchResults.textContent = "";
    if (query.trim().length < 2) {
      searchStatus.textContent = "Type to search the documentation.";
      return;
    }
    searchStatus.textContent = "Searching…";
    try {
      var engine = await pagefind();
      var response = await engine.search(query);
      var records = await Promise.all(
        response.results.slice(0, 8).map(function (result) { return result.data(); })
      );
      if (!records.length) {
        searchStatus.textContent = "No matching documentation found.";
        return;
      }
      searchStatus.textContent = records.length + " result" +
        (records.length === 1 ? "" : "s");
      records.forEach(function (record, index) {
        var item = document.createElement("li");
        var link = document.createElement("a");
        link.href = record.url;
        link.dataset.index = String(index);
        var title = document.createElement("span");
        title.className = "search-result__title";
        title.textContent = record.meta && record.meta.title
          ? record.meta.title
          : record.title || record.url;
        var excerpt = document.createElement("span");
        excerpt.className = "search-result__excerpt";
        excerpt.innerHTML = record.excerpt || "";
        link.appendChild(title);
        link.appendChild(excerpt);
        item.appendChild(link);
        searchResults.appendChild(item);
      });
      activeSearchIndex = -1;
    } catch (error) {
      searchStatus.textContent =
        "Search is not available yet. Run the documentation build to create the index.";
    }
  }

  if (searchInput) {
    searchInput.addEventListener("input", function () {
      window.clearTimeout(searchTimer);
      searchTimer = window.setTimeout(function () {
        runSearch(searchInput.value);
      }, 120);
    });
  }

  if (window.matchMedia) {
    window.matchMedia("(prefers-color-scheme: dark)")
      .addEventListener("change", function (event) {
        if (document.documentElement.dataset.themeChoice !== "system") return;
        document.documentElement.dataset.theme = event.matches ? "dark" : "light";
      });
  }
}());
