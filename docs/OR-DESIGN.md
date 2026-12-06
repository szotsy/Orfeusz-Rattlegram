# OR visual and interaction specification

## Brand

Orfeusz Rattlegram (OR) is a separate application and repository from Orfeusz Gateway (OG). It should feel like part of the same product family without copying OG-specific functionality.

### Launcher icon

- Use the existing OG icon's overall silhouette and visual construction as the reference.
- Replace the letters **OG** with **OR**.
- Recolor the main mark using the green associated with the Rattlegram snake.
- Keep the mark simple and legible at Android launcher sizes.
- The request is to reuse the green color direction, not to replace the OG icon with unrelated snake artwork.

## Application UI

### Overall appearance
- Dark theme by default.
- OG-like visual language: clean panels, subtle borders, consistent corner radii and compact information hierarchy.
- Green accent for active, connected and healthy states, and primary actions.
- Neutral text and surfaces; reserve warning and error colors for their semantic states.

### Navigation
- Keep the primary operating view easy to reach.
- Group secondary configuration into clearly named sections.
- Prefer expandable/clickable sections over a long settings page where practical.
- Maintain consistent navigation and back behavior.

### Status and feedback
- Present connection and operating state prominently.
- Distinguish inactive, connecting, connected, transmitting, receiving and error states where supported.
- Never display a state that is not backed by actual application state.

### Responsive behavior
- Support compact phone layouts and wider tablet layouts.
- Use additional tablet width for clearer grouping rather than stretching controls.
- Keep essential actions visible and touch-friendly.

## Localization

The planned supported languages are Hungarian, English, German and Russian. All new UI, settings and help text must be translated into all four languages before release.

## Implementation boundary

First establish a clean upstream build, then implement the OR identity and UI incrementally. This specification does not authorize inventing or claiming features absent from the implementation.
