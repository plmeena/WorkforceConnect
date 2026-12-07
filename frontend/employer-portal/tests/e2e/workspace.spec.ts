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

test("switches to the worker web workspace", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("button", { name: "Worker workspace" }).click();
  await expect(page.getByRole("heading", { name: "Make your availability visible" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Your worker profile" })).toBeVisible();
});

test("renders the staffing dashboard and calendar", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("LIVE STAFFING SNAPSHOT")).toBeVisible();
  await expect(page.getByText("SHIFT CALENDAR")).toBeVisible();
});

test("rejects unauthenticated server-side API proxy calls", async ({ request }) => {
  const response = await request.get("http://127.0.0.1:3000/api/backend/v1/identity/me");
  expect(response.status()).toBe(401);
});
