import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, test } from "vitest";
import type { GameNotice } from "@/lib/readiness-summary";
import { LaunchNotice } from "./LaunchNotice";

const BUTTON_TEXT = "Preparar aislamiento";

const render = (action: GameNotice["action"]) =>
  renderToStaticMarkup(
    <LaunchNotice
      notice={{ severity: "error", message: "No se inició.", action, dismissible: true }}
      onDismiss={() => undefined}
      onViewLogs={() => undefined}
      onPrepareIsolation={() => Promise.resolve(null)}
    />,
  );

describe("the launch notice", () => {
  test("has the button that prepares isolation when the notice asks for it", () => {
    expect(render("prepareIsolation")).toContain(BUTTON_TEXT);
  });

  test("has no such button on any other notice", () => {
    expect(render("viewLogs")).not.toContain(BUTTON_TEXT);
    expect(render(undefined)).not.toContain(BUTTON_TEXT);
  });
});
