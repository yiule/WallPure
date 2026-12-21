const NON_TEXT_INPUT_TYPES = new Set([
  "checkbox",
  "radio",
  "button",
  "submit",
  "reset",
  "range",
]);

function isHtmlElement(node: unknown): node is HTMLElement {
  return (
    typeof node === "object" &&
    node !== null &&
    "tagName" in node &&
    typeof (node as HTMLElement).tagName === "string"
  );
}

export function isTextInputTarget(target: EventTarget | null): boolean {
  if (!isHtmlElement(target)) return false;

  const checkElement = (el: HTMLElement): boolean => {
    const tag = el.tagName.toUpperCase();
    if (tag === "TEXTAREA" || tag === "SELECT") return true;
    if (tag === "INPUT") {
      const type = ((el as HTMLInputElement).type || "text").toLowerCase();
      return !NON_TEXT_INPUT_TYPES.has(type);
    }
    if (el.isContentEditable) return true;
    const ce = el.getAttribute?.("contenteditable");
    if (ce === "" || ce === "true" || ce === "plaintext-only") return true;
    return false;
  };

  if (checkElement(target)) return true;

  const closestEditable =
    typeof target.closest === "function"
      ? (target.closest(
          'textarea, select, input, [contenteditable=""], [contenteditable="true"], [contenteditable="plaintext-only"]'
        ) as HTMLElement | null)
      : null;

  return closestEditable ? checkElement(closestEditable) : false;
}

function isAnyInputElement(target: EventTarget | null): boolean {
  if (!isHtmlElement(target)) return false;
  const tag = target.tagName.toUpperCase();
  return tag === "INPUT" || isTextInputTarget(target);
}

export function shouldBlockShortcut(
  e: Pick<KeyboardEvent, "ctrlKey" | "metaKey" | "altKey" | "target">,
  keyType: "alpha" | "tab" | "space",
  activeElement: EventTarget | null = typeof document !== "undefined" ? document.activeElement : null
): boolean {
  if (e.ctrlKey || e.metaKey || e.altKey) return true;

  if (isTextInputTarget(e.target) || isTextInputTarget(activeElement)) {
    return true;
  }

  if (keyType === "space" || keyType === "tab") {
    if (isAnyInputElement(e.target) || isAnyInputElement(activeElement)) {
      return true;
    }
  }

  return false;
}
