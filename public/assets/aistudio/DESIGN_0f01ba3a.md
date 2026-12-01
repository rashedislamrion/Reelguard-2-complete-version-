---
name: Nocturne Focus
colors:
  surface: '#081421'
  surface-dim: '#081421'
  surface-bright: '#2e3a48'
  surface-container-lowest: '#040f1c'
  surface-container-low: '#101c2a'
  surface-container: '#15202e'
  surface-container-high: '#1f2b39'
  surface-container-highest: '#2a3644'
  on-surface: '#d7e3f6'
  on-surface-variant: '#bacabf'
  inverse-surface: '#d7e3f6'
  inverse-on-surface: '#26313f'
  outline: '#85948a'
  outline-variant: '#3b4a42'
  surface-tint: '#23e1a1'
  primary: '#80ffc7'
  on-primary: '#003825'
  primary-container: '#2ee6a6'
  on-primary-container: '#006244'
  inverse-primary: '#006c4b'
  secondary: '#7bd0ff'
  on-secondary: '#00354a'
  secondary-container: '#00a6e0'
  on-secondary-container: '#00374d'
  tertiary: '#ffe3c3'
  on-tertiary: '#452b00'
  tertiary-container: '#ffc069'
  on-tertiary-container: '#774d00'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  primary-fixed: '#52febc'
  primary-fixed-dim: '#23e1a1'
  on-primary-fixed: '#002114'
  on-primary-fixed-variant: '#005137'
  secondary-fixed: '#c4e7ff'
  secondary-fixed-dim: '#7bd0ff'
  on-secondary-fixed: '#001e2c'
  on-secondary-fixed-variant: '#004c69'
  tertiary-fixed: '#ffddb4'
  tertiary-fixed-dim: '#ffb955'
  on-tertiary-fixed: '#291800'
  on-tertiary-fixed-variant: '#633f00'
  background: '#081421'
  on-background: '#d7e3f6'
  surface-variant: '#2a3644'
typography:
  display-lg:
    fontFamily: Space Grotesk
    fontSize: 56px
    fontWeight: '700'
    lineHeight: 64px
    letterSpacing: -0.03em
  headline-lg:
    fontFamily: Space Grotesk
    fontSize: 32px
    fontWeight: '600'
    lineHeight: 40px
    letterSpacing: -0.02em
  headline-md:
    fontFamily: Space Grotesk
    fontSize: 24px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: Space Grotesk
    fontSize: 20px
    fontWeight: '500'
    lineHeight: 28px
  title-md:
    fontFamily: Hanken Grotesk
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Hanken Grotesk
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-md:
    fontFamily: Hanken Grotesk
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-sm:
    fontFamily: Hanken Grotesk
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  label-lg:
    fontFamily: Hanken Grotesk
    fontSize: 14px
    fontWeight: '600'
    lineHeight: 20px
    letterSpacing: 0.02em
  label-md:
    fontFamily: Hanken Grotesk
    fontSize: 12px
    fontWeight: '500'
    lineHeight: 16px
    letterSpacing: 0.04em
  label-sm:
    fontFamily: Hanken Grotesk
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 14px
    letterSpacing: 0.06em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  margin: 1.25rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.25rem
  space-xl: 1.75rem
---

## Brand & Style

This design system establishes a sanctuary-like, quiet utility aesthetic engineered for intentional digital friction and behavioral recovery. Rather than punishing the user through hostile friction, the interface communicates silent solidarity, non-judgmental accountability, and absolute focus. Designed specifically for an offline-first mobile environment (optimized for 412×915 portrait), the experience blends technical minimalism with deep, tactile organic surfaces.

- **Brand Archetype:** The Guardian & The Companion—quiet, non-intrusive, resolute, and compassionate.
- **Visual Motif:** Deep spatial voids punctuated by bio-luminescent signal points. The UI maintains generous negative space to reduce dopamine-driven visual fatigue, avoiding decorative noise in favor of high-legibility telemetry and soothing feedback.
- **Aesthetic Movement:** Deep-Dark Minimalism with tactical instrument elements: crisp 1dp hairline structural dividers, softly radiant status indicators, and generous physical padding that prevents micro-stress during interaction.

## Colors

The chromatic structure relies on a deliberate contrast between deep, non-emissive obsidian surfaces and vibrant, purposeful luminescence. The palette eliminates distraction and prioritizes immediate cognitive readability of daily metrics.

### Functional Palette
- **Background (`#0A0E14`):** Base canvas layer for the root viewport. Deeply muted to minimize OLED pixel power and eye strain.
- **Surface (`#111722`):** Primary underlying container structure for structural sheets, tab bars, and sticky controls.
- **Card Base (`#161E2B`):** Standard interactive container level for standard dashboard components and passive tracking modules.
- **Card Elevated (`#1C2635`):** Raised container surface for actionable elements, modal sheets, and active focus triggers.
- **Outline / Border (`#263042`):** Structural 1dp perimeter stroke that anchors floating cards to the canvas without high-contrast friction.
- **Text Primary (`#F1F5F9`):** Pure readability token for primary statistics, titles, and imperative labels.
- **Text Secondary (`#8B97A8`):** Restrained slate tone for structural units, metadata, descriptions, and passive labels.

### Chromatic States & Progress Feedback
- **Optimal Zone (0% – 69%):** Primary Mint (`#2EE6A6`). Reinforces calm composure, self-regulation, and healthy cognitive baseline.
- **Threshold Zone (70% – 99%):** Warning Amber (`#FFB547`). Acts as an ambient cautionary cue and streak indicator. Gentle, alerting, non-punitive.
- **Limit Reached (100%+):** Danger Red (`#FF6B6B`). Hard stop status signaling session exhaustion and intervention enforcement.
- **Secondary Sky (`#38BDF8`):** Utility accent reserved for telemetry insights, time intervals, and secondary actions.

## Typography

The typographic hierarchy pairs the technical, structural precision of **Space Grotesk** with the balanced neutrality of **Hanken Grotesk**.

- **Numerics & Counter Displays:** Large counters leverage `display-lg` in Space Grotesk. Tabular figures ensure reel tallies update without layout jitter.
- **Breathing Room & Padding:** All metric displays require explicit vertical and horizontal label clearance (`lineHeight` set intentionally higher than standard cap-height) to prevent clipping when rendering dynamic tracking numbers on dense 412dp viewport screens.
- **Hierarchy of Guidance:** Micro-labels and telemetry keys leverage `label-sm` with widened tracking to preserve legibility against deep dark containers.

## Layout & Spacing

Designed specifically around the **412×915 portrait** viewport standard for Android. The layout embraces an expansive vertical rhythm that avoids information packing, deliberately instilling peace and self-restraint.

- **Grid Architecture:** 4-column dynamic grid system with `1.25rem` (20dp) outer screen margins and `1rem` (16dp) column gutters.
- **Vertical Hierarchy:** Content chunks are stacked using `space-lg` (20dp) and `space-xl` (28dp) distances. Touch surfaces maintain a strict minimum bounding target of 48×48dp.
- **Safe Boundary Strategy:** Generous padding ensures dynamic tallies and high-contrast counters are buffered from edge clipping, ensuring that Android system bars and gestures never collide with metrics or cancel triggers.

## Elevation & Depth

Visual hierarchy is communicated through **Tonal Layering and Hairline Definition**, deliberately omitting traditional diffused drop shadows to prevent artificial visual haze on deep OLED screens.

- **Base Void (`#0A0E14`):** Ground level. No borders, pure absorption.
- **Level 1 Container (`#161E2B`):** Bound by a continuous `1dp solid #263042` border. Acts as the primary content block.
- **Level 2 Container (`#1C2635`):** Raised card state or interactive selection state, also encased in `1dp solid #263042`.
- **Glow Accents (Active States):** When limits or alerts trigger, depth is emphasized using a disciplined 12dp to 16dp radial atmospheric blur directly behind the gauge elements using the active state color (`#2EE6A6`, `#FFB547`, or `#FF6B6B`) at 12% opacity.

## Shapes

The geometric personality of this design system is anchored around a signature **20dp curvature** (`rounded-xl` equivalent in this configuration) for all dominant interactive containers and module cards.

- **Cards & Modals:** Built with a uniform 20dp corner radius (`1.25rem`), providing a tactile pebble-like impression that feels smooth and calming.
- **Pills, Badges & Chips:** Fully pill-shaped with `9999px` radii, creating a distinct visual contrast against rectangular telemetry cards.
- **Inner Interactive Targets (Inputs, Internal Buttons):** Styled with `0.5rem` to `0.75rem` (8dp to 12dp) corner radii to mirror the continuous nested proportion of the parent cards.

## Components

### 1. Counter Cards & Progress Rings
- **Container:** Background `#161E2B`, 1dp stroke `#263042`, 20dp border-radius.
- **Progress Ring / Bar:** Track stroke `#263042` with 8dp thickness. Indicator stroke color dynamically maps to current threshold:
  - `< 70%`: `#2EE6A6` (Mint)
  - `70% - 99%`: `#FFB547` (Amber)
  - `100%`: `#FF6B6B` (Danger)
- **Counter Metric:** Numerical value rendered in Space Grotesk `display-lg`, center-aligned with non-clipping safe bounds.

### 2. Action Buttons
- **Primary:** Mint `#2EE6A6` solid background, `#0A0E14` bold text, pill-shaped radius (`9999px`), minimum height 52dp. Active touch state drops opacity to 85%.
- **Secondary / Ghost:** Surface `#1C2635`, 1dp stroke `#263042`, `#F1F5F9` text, 12dp radius.
- **Intervention / Stop:** Danger `#FF6B6B` background with `#0A0E14` bold text. Used exclusively when breaking sessions or acknowledging hard stops.

### 3. Chips & Telemetry Badges
- **Structure:** Pill shape (`9999px`), internal horizontal padding 12dp, vertical padding 6dp.
- **Styling:** Neutral dark `#111722` fill with 1dp border `#263042`. Left-aligned 6dp status dot matching the progress color status.

### 4. Input Fields & Limit Selectors
- **Input Canvas:** `#111722` base fill with 1dp `#263042` border. 12dp border radius.
- **Active Focus:** Border transitions crisply to `#38BDF8` with zero glow to preserve clean utilitarian precision.
- **Typography:** `#F1F5F9` input value, `#8B97A8` placeholder text.

### 5. Checkboxes & Radio Toggles
- **Radio / Checkbox Shell:** 22dp diameter, 1.5dp `#263042` outer border.
- **Selected State:** Filled with `#2EE6A6`, with a high-contrast `#0A0E14` check icon or inner dot.

### 6. Blocking Shield Overlay (Intervention Screen)
- **Modal Fill:** `#0A0E14` at 96% opacity with a structural card container `#161E2B` centered in view.
- **Visuals:** Dominant Danger `#FF6B6B` status glyph, countdown counter in `headline-lg`, and deliberate breathing space to de-escalate habituated compulsive scrolling loops.