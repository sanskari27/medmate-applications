import { describe, expect, it } from "vitest";
import type { Account, Session } from "../auth/authTypes";
import { ApiError, faultText, request } from "./httpService";

function account(role: Account["role"] = "master"): Account {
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
    account: account(),
  };
}

async function rejected(run: () => Promise<unknown>): Promise<unknown> {
  try {
    await run();
  } catch (error) {
    return error;
  }
  throw new Error("expected the request to fail");
}

describe("request", () => {
  it("refreshes an expired access token once and retries", async () => {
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
      return new Response(JSON.stringify({ ...account(), pinConfigured: true }), { status: 200 });
    };

    const result = await request("/auth/pin", { pin: "1234" }, session(), fetchImpl);
    expect(result.session?.accessToken).toBe("access-2");
    expect(calls).toHaveLength(3);
    expect(calls[2]?.authorization).toBe("Bearer access-2");
    expect(JSON.parse(sessionStorage.getItem("doctorconsole.session") ?? "{}").accessToken).toBe(
      "access-2",
    );
  });

  it("clears the session when refresh fails", async () => {
    sessionStorage.setItem("doctorconsole.session", JSON.stringify(session()));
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

    const error = await rejected(() => request("/auth/pin", { pin: "1234" }, session(), fetchImpl));
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).code).toBe("refresh_token_rejected");
    expect((error as ApiError).message).toBe("Sign in again. This session is no longer valid.");
    expect(sessionStorage.getItem("doctorconsole.session")).toBeNull();
  });

  it("clears the session when refresh cannot connect", async () => {
    sessionStorage.setItem("doctorconsole.session", JSON.stringify(session()));
    const fetchImpl: typeof fetch = async (input) => {
      if (String(input).endsWith("/auth/refresh")) throw new TypeError("Failed to fetch");
      return new Response(
        JSON.stringify({
          code: "access_token_expired",
          detail: "The access token has expired.",
        }),
        { status: 401 },
      );
    };

    const error = await rejected(() => request("/auth/pin", { pin: "1234" }, session(), fetchImpl));
    expect((error as ApiError).message).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
    expect(sessionStorage.getItem("doctorconsole.session")).toBeNull();
  });

  it("shows a specific problem detail as written", async () => {
    const fetchImpl: typeof fetch = async () =>
      new Response(
        JSON.stringify({
          code: "phone_taken",
          detail: "An account already uses this phone number.",
        }),
        { status: 409 },
      );
    const error = await rejected(() =>
      request("/auth/signup/otp", { phone: "9886012345" }, null, fetchImpl),
    );
    expect((error as ApiError).message).toBe("An account already uses this phone number.");
  });

  it("replaces a generic problem detail", async () => {
    const fetchImpl: typeof fetch = async () =>
      new Response(JSON.stringify({ code: "unexpected_error", detail: "Request failed" }), {
        status: 500,
      });
    const error = await rejected(() =>
      request("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    );
    expect((error as ApiError).message).toBe(
      "The clinic server failed while handling this request. Try again.",
    );
  });

  it("uses field details in place of a generic summary", async () => {
    const fetchImpl: typeof fetch = async () =>
      new Response(
        JSON.stringify({
          code: "validation_failed",
          detail: "Check the highlighted fields.",
          fields: [{ name: "email", detail: "Enter an email address." }],
        }),
        { status: 400 },
      );
    const error = await rejected(() => request("/auth/signup/otp", {}, null, fetchImpl));
    expect((error as ApiError).message).toBe("Enter an email address.");
  });

  it("names the status when the error body cannot be read", async () => {
    const fetchImpl: typeof fetch = async () =>
      new Response("nope", { status: 502, headers: { "content-type": "text/html" } });
    const error = await rejected(() =>
      request("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    );
    expect((error as ApiError).message).toBe(
      "The clinic server failed while handling this request. Try again.",
    );
  });

  it("does not refresh when the session was rejected for another reason", async () => {
    const paths: string[] = [];
    const fetchImpl: typeof fetch = async (input) => {
      paths.push(String(input));
      return new Response(
        JSON.stringify({
          code: "unauthorized",
          detail: "Sign in again. This session was not accepted.",
        }),
        { status: 401 },
      );
    };
    const error = await rejected(() => request("/auth/pin", { pin: "1234" }, session(), fetchImpl));
    expect(paths).toHaveLength(1);
    expect((error as ApiError).code).toBe("unauthorized");
  });

  it("clears the session when refresh returns an unreadable session", async () => {
    sessionStorage.setItem("doctorconsole.session", JSON.stringify(session()));
    const fetchImpl: typeof fetch = async (input) => {
      if (String(input).endsWith("/auth/refresh")) {
        return new Response(JSON.stringify({ accessToken: 1 }), { status: 200 });
      }
      return new Response(
        JSON.stringify({
          code: "access_token_expired",
          detail: "The access token has expired.",
        }),
        { status: 401 },
      );
    };
    const error = await rejected(() => request("/auth/pin", { pin: "1234" }, session(), fetchImpl));
    expect((error as ApiError).code).toBe("refresh_token_rejected");
    expect((error as ApiError).message).toBe(
      "Sign in again. The clinic server returned a session that could not be read.",
    );
    expect(sessionStorage.getItem("doctorconsole.session")).toBeNull();
  });

  it("names each status when the detail is generic", async () => {
    const cases: Array<[number, string]> = [
      [400, "The clinic server rejected this input. Check the fields and try again."],
      [401, "Sign in again. This session was not accepted."],
      [403, "You do not have permission for this action."],
      [404, "That record was not found."],
      [409, "This conflicts with a record that already exists."],
      [503, "The clinic server is unavailable. Try again in a moment."],
      [418, "The clinic server returned status 418 and no explanation."],
    ];
    for (const [status, message] of cases) {
      const fetchImpl: typeof fetch = async () =>
        new Response(JSON.stringify({ detail: "Request failed.", code: "unexpected_error" }), {
          status,
        });
      const error = await rejected(() =>
        request("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
      );
      expect((error as ApiError).message).toBe(message);
    }
  });

  it("names a dropped connection when the status is zero", async () => {
    const fetchImpl: typeof fetch = async () =>
      ({
        status: 0,
        ok: false,
        json: async () => {
          throw new SyntaxError("empty");
        },
      }) as Response;
    const error = await rejected(() =>
      request("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    );
    expect((error as ApiError).message).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
  });

  it("joins field sentences when the summary is not text", async () => {
    const fetchImpl: typeof fetch = async () =>
      new Response(
        JSON.stringify({
          detail: null,
          code: null,
          fields: [null, "x", { detail: 4 }, { detail: "   " }, { detail: "Enter your name." }],
        }),
        { status: 400 },
      );
    const error = (await rejected(() =>
      request("/auth/signup/otp", {}, null, fetchImpl),
    )) as ApiError;
    expect(error.message).toBe("Enter your name.");
    expect(error.code).toBe("unexpected_error");
  });

  it("names the connection when the network fails", async () => {
    const fetchImpl: typeof fetch = async () => {
      throw new TypeError("Failed to fetch");
    };
    const error = await rejected(() =>
      request("/auth/login/otp", { phone: "9886012345" }, null, fetchImpl),
    );
    expect((error as ApiError).message).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
  });
});

describe("faultText", () => {
  it("keeps a specific error and replaces a generic one", () => {
    expect(faultText(new ApiError("Phone is taken.", "phone_taken", 409))).toBe("Phone is taken.");
    expect(faultText(new Error("The phone number is already registered."))).toBe(
      "The phone number is already registered.",
    );
    expect(faultText(new Error("Request failed."))).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
    expect(faultText(new Error("   "))).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
    expect(faultText(null)).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
  });
});
