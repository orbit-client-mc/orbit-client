import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, test } from "vitest";
import { SecurityPanel } from "./SecurityPanel";

/** The attribute itself, not the `disabled:` styles every control carries. */
const DISABLED = /\sdisabled=""/;

const render = (isolateGame: boolean) =>
  renderToStaticMarkup(
    <SecurityPanel
      isolateGame={isolateGame}
      onChangeIsolation={() => Promise.resolve(null)}
      loadIsolationStatus={() => new Promise(() => undefined)}
    />,
  );

describe("the Security tab", () => {
  test("shows the switch, off, and waits for the status before it can be used", () => {
    const html = render(false);

    expect(html).toContain("Aislar el juego del resto del PC");
    expect(html).toContain('role="switch"');
    expect(html).toContain('aria-checked="false"');
    expect(html).toMatch(DISABLED);
    expect(html).toContain("El juego se inicia sin aislar.");
  });

  test("can be turned off even before the status is known", () => {
    const html = render(true);

    expect(html).toContain('aria-checked="true"');
    expect(html).not.toMatch(DISABLED);
  });

  test("says what isolation does not cover", () => {
    const html = render(true);

    expect(html).toContain("El juego se inicia aislado.");
    expect(html).toContain("localhost");
    expect(html).toContain("sesión de tu cuenta");
    expect(html).toContain("no lo inicies después sin aislar");
  });
});
