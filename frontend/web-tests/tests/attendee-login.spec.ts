import { expect, test } from "@playwright/test";

test("attendee can sign in and browse scrollable screens", async ({ page }) => {
  const email = process.env.VENT_TEST_EMAIL;
  const otp = process.env.VENT_TEST_OTP;
  const eventTitle = process.env.VENT_TEST_EVENT;
  test.skip(!email || !otp, "Set VENT_TEST_EMAIL and VENT_TEST_OTP to run the live login flow.");

  await page.goto("/");
  await expect(page.getByText("Your seat is waiting.")).toBeVisible();
  await page.getByRole("textbox").first().fill(email!);
  await page.getByRole("button", { name: "Send code" }).click();

  await expect(page.getByText("Check your email")).toBeVisible();
  await page.getByRole("textbox").first().fill(otp!);
  const verifiedResponse = page.waitForResponse((response) => response.url().includes("/api/v1/auth/otp/verify"));
  await page.getByRole("button", { name: "Verify and continue" }).click();
  const verified = await verifiedResponse;
  const tokens = await verified.json() as { accessToken: string; refreshToken?: string };

  try {
    if (eventTitle) {
      const event = page.getByText(eventTitle, { exact: true });
      if (await event.isVisible().catch(() => false)) await event.click();
    }

    const scheduleTab = page.getByRole("button", { name: "Schedule" });
    await expect(scheduleTab).toBeVisible({ timeout: 30_000 });
    await scheduleTab.click();
    await page.mouse.wheel(0, 900);

    await page.getByRole("button", { name: "Quests" }).click();
    await expect(page.getByText("Your points", { exact: true })).toBeVisible();
    await page.mouse.wheel(0, 1200);
    await expect(page.getByText("Leaderboard", { exact: true })).toBeVisible();

    await page.getByRole("button", { name: "Profile" }).click();
    await expect(page.getByText("Your Wrapped", { exact: true })).toBeVisible();
    await page.getByText("Close", { exact: true }).click();
    await page.getByRole("button", { name: "Pass" }).click();
    await expect(page.getByText("Your pass", { exact: true })).toBeVisible();
    await page.getByText("Directions to my seat", { exact: true }).click();
    await expect(page.getByText(/^Seat /)).toBeVisible();
    await page.getByText("Back to pass", { exact: true }).click();
    await expect(page.getByText("Your pass", { exact: true })).toBeVisible();
  } finally {
    const apiUrl = process.env.VENT_API_URL ?? "https://vent-zeta-dun.vercel.app";
    const cookies = await page.context().cookies(apiUrl);
    const refreshToken = tokens.refreshToken || cookies.find((cookie) => cookie.name === "vent_refresh")?.value || "";
    const logout = await page.context().request.post(`${apiUrl}/api/v1/auth/logout`, {
      headers: { Authorization: `Bearer ${tokens.accessToken}` },
      data: { refreshToken },
    });
    expect(logout.status()).toBe(204);
  }
});
