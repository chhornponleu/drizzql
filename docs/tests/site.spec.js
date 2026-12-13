const { test, expect } = require("@playwright/test");
const AxeBuilder = require("@axe-core/playwright").default;

test("landing page is usable at desktop and mobile widths", async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("./");

  await expect(
    page.getByRole("heading", {
      name: "Typed SQL for Java, without hiding SQL."
    })
  ).toBeVisible();
  await expect(page.getByRole("link", { name: "Start building" })).toBeVisible();

  const desktopOverflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth
  );
  expect(desktopOverflow).toBe(false);

  await page.setViewportSize({ width: 375, height: 812 });
  const mobileOverflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth
  );
  expect(mobileOverflow).toBe(false);
  await expect(page.getByRole("button", { name: "Open documentation menu" }))
    .toBeVisible();
});

test("search opens from the keyboard and returns documentation", async ({
  page
}) => {
  await page.goto("./getting-started/quickstart/");
  await page.keyboard.press("Control+k");

  const dialog = page.getByRole("dialog");
  await expect(dialog).toBeVisible();
  await dialog.getByRole("searchbox").fill("repository");
  await expect(dialog.locator(".search-results a")).toHaveCount(8, {
    timeout: 10_000
  });
  await expect(dialog.locator(".search-results a").first()).toBeVisible();

  await page.keyboard.press("Escape");
  await expect(dialog).not.toBeVisible();
});

test("theme and build-tool tabs are interactive", async ({ page }) => {
  await page.goto("./");

  await page.locator("[data-theme-select]").selectOption("dark");
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");

  await page.getByRole("tab", { name: "Gradle" }).click();
  await expect(page.locator("#install-gradle")).toBeVisible();
  await expect(page.locator("#install-maven")).toBeHidden();
});

test("legacy routes redirect to canonical documentation", async ({ page }) => {
  await page.goto("./usage/repository/");
  await expect(page).toHaveURL(/\/repositories\/define-a-repository\/$/);
  await expect(
    page.getByRole("heading", { name: "Define a repository", level: 1 })
  ).toBeVisible();
});

test("mobile menu and table of contents work", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("./getting-started/quickstart/");

  const menu = page.locator(".nav-toggle");
  await menu.click();
  await expect(menu).toHaveAttribute("aria-expanded", "true");
  await expect(page.locator("#docs-sidebar")).toBeInViewport();

  await page.locator("#docs-sidebar a[aria-current='page']").click();
  await expect(page.getByRole("heading", { name: "Quick start", level: 1 }))
    .toBeVisible();

  await page.getByRole("button", { name: "On this page" }).click();
  await expect(page.locator("[data-mobile-toc] a").first()).toBeVisible();
});

test("representative pages have no serious accessibility violations", async ({
  page
}) => {
  for (const path of ["./", "./getting-started/quickstart/"]) {
    await page.goto(path);
    const results = await new AxeBuilder({ page }).analyze();
    const serious = results.violations.filter((violation) =>
      ["serious", "critical"].includes(violation.impact)
    );
    expect(serious).toEqual([]);
  }

  await page.goto("./getting-started/quickstart/");
  await page.locator("[data-theme-select]").selectOption("dark");
  const darkResults = await new AxeBuilder({ page }).analyze();
  expect(
    darkResults.violations.filter((violation) =>
      ["serious", "critical"].includes(violation.impact)
    )
  ).toEqual([]);
});
