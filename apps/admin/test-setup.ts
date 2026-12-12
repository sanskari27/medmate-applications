import { ReadableStream } from "node:stream/web";

// jsdom's Blob has no stream(). Node 22 fetch calls it for blob bodies.
if (typeof Blob.prototype.stream !== "function") {
  Object.defineProperty(Blob.prototype, "stream", {
    configurable: true,
    value(this: Blob) {
      const pending = this.arrayBuffer();
      return new ReadableStream({
        async start(controller) {
          controller.enqueue(new Uint8Array(await pending));
          controller.close();
        },
      });
    },
  });
}
