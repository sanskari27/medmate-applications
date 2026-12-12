export class RequestError extends Error {
  readonly status: number;
  readonly detail: string | null;

  constructor(status: number, detail: string | null) {
    super(detail ?? "");
    this.name = "RequestError";
    this.status = status;
    this.detail = detail;
  }
}
