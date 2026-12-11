"use client";

import { useEffect, useState } from "react";

export function TypewriterHeading({ text, className }: { text: string; className?: string }) {
  const [visibleText, setVisibleText] = useState("");

  useEffect(() => {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      setVisibleText(text);
      return;
    }

    let index = 0;
    let timeout = 0;
    setVisibleText("");
    const revealNextCharacter = () => {
      index += 1;
      setVisibleText(text.slice(0, index));
      if (index < text.length) timeout = window.setTimeout(revealNextCharacter, 12);
    };
    timeout = window.setTimeout(revealNextCharacter, 0);
    return () => window.clearTimeout(timeout);
  }, [text]);

  return <h1 className={className} aria-label={text}><span aria-hidden="true">{visibleText}</span></h1>;
}
