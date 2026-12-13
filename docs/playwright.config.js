const { defineConfig } = require("@playwright/test");

module.exports = defineConfig({
  testDir: "./tests",
  timeout: 30_000,
  fullyParallel: true,
  use: {
    baseURL: "http://127.0.0.1:4000/drizzql/",
    browserName: "chromium",
    colorScheme: "light",
    trace: "retain-on-failure"
  },
  webServer: {
    command:
      "BUNDLE_PATH=vendor/bundle bundle exec jekyll serve --host 127.0.0.1 --port 4000 --baseurl /drizzql --skip-initial-build --no-watch",
    port: 4000,
    reuseExistingServer: true,
    timeout: 30_000
  }
});
