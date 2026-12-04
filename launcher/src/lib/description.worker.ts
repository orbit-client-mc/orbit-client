import { parseDescription } from "./description-tree";

self.onmessage = (event: MessageEvent<string>) => {
  self.postMessage(parseDescription(event.data));
};
