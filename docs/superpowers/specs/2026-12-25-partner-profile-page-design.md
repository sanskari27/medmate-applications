# Partner console profile page

**Why:** on phones the Licences card sits off-screen, on desktop the GSTIN and its Replace button are cut off, opening hours fill most of the page, and nothing near Save says why it is disabled.

## Approaches
1. Tabs: shorter pages, but an error can hide in a closed tab.
2. View first, with Edit per section: calmer, but adds clicks, and all sections still save together.
3. **Picked by the owner (2026-12-25): one page with a section menu.**

## Design
- Header: store banner, logo, name, city, phone, and how many of the 5 licences have both a number and a file.
- Menu: stays in view on wide screens, a row of chips below 1280px. A dot marks a section with an error.
- Sections: Business, Location, Opening hours, Licences & tax, Invoice details, More details.
- Opening hours: one line per day and "Copy Monday to all days". The setup wizard shares this component.
- Invoice details: read-only, with a link to Invoice Settings, where they are edited.
- Save bar: at the bottom, only when something changed. It names the problem and moves the focus to that field.

## Not included
Server changes, new fields, changes to the review rules.
