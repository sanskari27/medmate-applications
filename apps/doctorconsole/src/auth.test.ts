import assert from "node:assert/strict";
import test from "node:test";
import {
  ApiError,
  postJson,
  roleLabel,
  type Account,
  type Session,
} from "./auth.ts";

function account(role: Account["role"]): Account {
  return {
    id: "account-id",
    accountType: "user",
    role,
    phone: "+919876543210",
    email: "ada@example.com",
    displayName: "Ada",
    masterId: "account-id",
    pinConfigured: false,
  };
}

function session(token = "access-1"): Session {
  return {
    accessToken: token,
    tokenType: "Bearer",
    expiresIn: 180,
    refreshToken: "refresh-1",
    refreshExpiresIn: 1800,
    account: account("master"),
  };
}

test("role labels name the clinic account", () => {
  assert.equal(roleLabel(account("master")), "Master");
  assert.equal(roleLabel(account("reception")), "Reception");
  assert.equal(roleLabel(account("nurse")), "Nurse");
  assert.equal(roleLabel(account("lab")), "Lab");
  assert.equal(roleLabel(account("accounts")), "Accounts");
  assert.equal(roleLabel(account("admin")), "Admin");
  assert.equal(
    roleLabel({ ...account(null), accountType: "admin", masterId: null }),
    "Platform admin",
  );
});

test("an expired access token refreshes once and retries", async () => {
  const calls: { path: string; authorization: string | null }[] = [];
  const fetchImpl: typeof fetch = async (input, init) => {
    const path = String(input);
    const headers = new Headers(init?.headers);
    calls.push({ path, authorization: headers.get("authorization") });
    if (
      path.endsWith("/auth/pin") &&
      calls.filter((call) => call.path.endsWith("/auth/pin")).length === 1
    ) {
      return new Response(
        JSON.stringify({
          code: "access_token_expired",
          detail: "The access token has expired.",
        }),
        { status: 401 },
      );
    }
    if (path.endsWith("/auth/refresh")) {
      return new Response(JSON.stringify(session("access-2")), { status: 200 });
    }
    return new Response(
      JSON.stringify({ ...account("master"), pinConfigured: true }),
      {
        status: 200,
      },
    );
  };

  const result = await postJson(
    "/auth/pin",
    { pin: "1234" },
    session(),
    fetchImpl,
  );
  assert.equal(result.session?.accessToken, "access-2");
  assert.equal(calls.length, 3);
  assert.equal(calls[2]?.authorization, "Bearer access-2");
});

test("a failed refresh clears the session", async () => {
  const fetchImpl: typeof fetch = async (input) => {
    const path = String(input);
    if (path.endsWith("/auth/refresh")) {
      return new Response(
        JSON.stringify({
          code: "refresh_token_rejected",
          detail: "Sign in again. This session is no longer valid.",
        }),
        { status: 401 },
      );
    }
    return new Response(
      JSON.stringify({
        code: "access_token_expired",
        detail: "The access token has expired.",
      }),
      { status: 401 },
    );
  };

  await assert.rejects(
    () => postJson("/auth/pin", { pin: "1234" }, session(), fetchImpl),
    (error: unknown) =>
      error instanceof ApiError &&
      error.code === "refresh_token_rejected" &&
      error.message === "Sign in again. This session is no longer valid.",
  );
});

test("a specific problem detail is shown as written", async () => {
  const fetchImpl: typeof fetch = async () =>
    new Response(
      JSON.stringify({
        code: "phone_taken",
        detail: "An account already uses this phone number.",
      }),
      { status: 409 },
    );
  await assert.rejects(
    () =>
      postJson("/auth/signup/otp", { phone: "9886012345" }, null, fetchImpl),
    (error: unknown) =>
      error instanceof ApiError &&
      error.message === "An account already uses this phone number.",
  );
});

test("a generic problem detail is replaced", async () => {
  const fetchImpl: typeof fetch = async () =>
    new Response(
      JSON.stringify({ code: "unexpected_error", detail: "Request failed" }),
      { status: 500 },
    );
  await assert.rejects(
    () => postJson("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    (error: unknown) =>
      error instanceof ApiError &&
      error.message ===
        "The clinic server failed while handling this request. Try again.",
  );
});

test("field details replace a generic summary", async () => {
  const fetchImpl: typeof fetch = async () =>
    new Response(
      JSON.stringify({
        code: "validation_failed",
        detail: "Check the highlighted fields.",
        fields: [{ name: "email", detail: "Enter an email address." }],
      }),
      { status: 400 },
    );
  await assert.rejects(
    () => postJson("/auth/signup/otp", {}, null, fetchImpl),
    (error: unknown) =>
      error instanceof ApiError && error.message === "Enter an email address.",
  );
});

test("an unreadable error body names the status", async () => {
  const fetchImpl: typeof fetch = async () =>
    new Response("nope", {
      status: 502,
      headers: { "content-type": "text/html" },
    });
  await assert.rejects(
    () => postJson("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    (error: unknown) =>
      error instanceof ApiError &&
      error.message ===
        "The clinic server failed while handling this request. Try again.",
  );
});

test("a network failure names the connection", async () => {
  const fetchImpl: typeof fetch = async () => {
    throw new TypeError("Failed to fetch");
  };
  await assert.rejects(
    () => postJson("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    (error: unknown) =>
      error instanceof ApiError &&
      error.message ===
        "Could not reach the clinic server. Check your connection and try again.",
  );
});
