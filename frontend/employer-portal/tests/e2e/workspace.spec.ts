import { expect, test } from "@playwright/test";

test.beforeEach(async ({ page }) => {
  await page.route("**/api/auth/session**", route =>
    route.fulfill({ status: 200, contentType: "application/json", body: "null" })
  );
});

test("shows employer workspace and requires OIDC sign-in", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Put every available hour to work." })).toBeVisible();
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
  await expect(page.getByText("Sign-in required")).toBeVisible();
});

test("does not expose a role workspace before authentication", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("Sign in to open your workspace")).toBeVisible();
  await expect(page.getByRole("button", { name: "Worker workspace" })).toHaveCount(0);
});

test("renders the staffing dashboard and calendar", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("LIVE STAFFING SNAPSHOT")).toBeVisible();
  await expect(page.getByText("SHIFT CALENDAR")).toBeVisible();
  await expect(page.getByRole("button", { name: "Month" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Week" })).toBeVisible();
  await expect(page.getByText("Open shifts", { exact: true })).toBeVisible();
});

test("rejects unauthenticated server-side API proxy calls", async ({ request }) => {
  const response = await request.get("http://127.0.0.1:3000/api/backend/v1/identity/me");
  expect(response.status()).toBe(401);
});


test("switches the shift planner between month and week matrix views", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByRole("button", { name: "Month" })).toBeVisible();
  await page.getByRole("button", { name: "Week" }).click();
  await expect(page.getByRole("button", { name: "Week" })).toHaveClass(/selected/);
  await page.getByRole("button", { name: "Month" }).click();
  await expect(page.getByRole("button", { name: "Month" })).toHaveClass(/selected/);
});
