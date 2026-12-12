// Minimal offline stand-in for @types/ws, used only when it cannot be installed (see README).
declare module "ws" {
  import { EventEmitter } from "node:events";
  import type { Server } from "node:https";
  import type { IncomingMessage } from "node:http";
  export class WebSocket extends EventEmitter {
    static readonly OPEN: number;
    readonly readyState: number;
    constructor(url: string, opts?: Record<string, unknown>);
    send(data: string | Buffer): void;
    close(code?: number, reason?: string): void;
    terminate(): void;
  }
  export class WebSocketServer extends EventEmitter {
    readonly clients: Set<WebSocket>;
    constructor(opts: { server: Server; path?: string; maxPayload?: number });
    on(ev: "connection", cb: (ws: WebSocket, req: IncomingMessage) => void): this;
    close(cb?: () => void): void;
  }
}
