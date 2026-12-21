import { fireEvent, render, screen, within } from "@testing-library/svelte";
import { describe, expect, it } from "vitest";
import type { InsectSpeciesView } from "#lib/api/index.ts";
import { battus } from "#lib/api/fixtures/battus.ts";
import SpeciesCard from "./SpeciesCard.svelte";

function variant(change: Partial<InsectSpeciesView>): InsectSpeciesView {
    return { ...battus, ...change };
}

describe("SpeciesCard", () => {
    it("names the species and walks its ranks", () => {
        render(SpeciesCard, { card: battus });

        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(
            "Pipevine Swallowtail",
        );
        const crumbs = within(
            screen.getByRole("navigation", { name: "Classification" }),
        ).getAllByRole("listitem");
        expect(
            crumbs.map((li) => li.textContent?.replace(/\s+/g, " ").trim()),
        ).toEqual([
            "Order Lepidoptera",
            "Family Papilionidae",
            "Genus Battus",
            "Species Battus philenor",
        ]);
    });

    it("shows its kind and role, and says nothing of a collection to an anonymous viewer", () => {
        render(SpeciesCard, { card: battus });

        expect(screen.getByText("Insect")).toBeTruthy();
        expect(screen.getByText("Keystone")).toBeTruthy();
        expect(screen.getByText("Beneficial")).toBeTruthy();
        expect(screen.queryByText("In your collection")).toBeNull();
    });

    it("tells a collector the species is in their collection", () => {
        render(SpeciesCard, {
            card: variant({ viewer: { signedIn: true, collected: true } }),
        });

        expect(screen.getByText("In your collection")).toBeTruthy();
    });

    it("reads the description at the depth chosen", async () => {
        render(SpeciesCard, { card: battus });

        expect(screen.getByText(battus.description.elementary)).toBeTruthy();
        await fireEvent.click(screen.getByRole("radio", { name: /Wonder/ }));
        expect(screen.getByText(battus.description.preschool)).toBeTruthy();
    });

    it("connects back to the web, centred on the species", () => {
        render(SpeciesCard, { card: battus });

        expect(
            screen
                .getByRole("link", { name: "See how it connects" })
                .getAttribute("href"),
        ).toBe("/app/?focus=insects%2Fbattus-philenor");
    });

    it("lists where the adults drink, each a thread into the web", () => {
        render(SpeciesCard, { card: battus });

        const radish = screen.getByRole("link", { name: "Raphanus sativus" });
        expect(radish.getAttribute("href")).toBe(
            "/app/?focus=plants%2Fraphanus-sativus",
        );
        expect(screen.getAllByRole("listitem").length).toBeGreaterThan(
            battus.nectarSources.length,
        );
    });

    it("shows the field marks and the broods", () => {
        render(SpeciesCard, { card: battus });

        expect(screen.getByText("scaled wings")).toBeTruthy();
        expect(
            screen.getByRole("heading", { name: "Broods: indeterminate" }),
        ).toBeTruthy();
    });
});

describe("StageArmour", () => {
    it("opens on the first defended stage, and each pill switches the note", async () => {
        render(SpeciesCard, { card: battus });

        const egg = battus.stages[0];
        const adult = battus.stages[3];
        if (!egg?.defence?.note || !adult?.defence?.note)
            throw new Error("the fixture lost its stages");
        expect(
            screen
                .getByRole("tab", { name: "Egg" })
                .getAttribute("aria-selected"),
        ).toBe("true");
        expect(screen.getByText(egg.defence.note)).toBeTruthy();

        await fireEvent.click(screen.getByRole("tab", { name: "Adult" }));

        expect(
            screen
                .getByRole("tab", { name: "Adult" })
                .getAttribute("aria-selected"),
        ).toBe("true");
        expect(screen.getByText(adult.defence.note)).toBeTruthy();
        expect(screen.queryByText(egg.defence.note)).toBeNull();
    });
});

describe("PhotoViewer", () => {
    const second = {
        photo: "019b2a00-0003-7000-8000-000000000099",
        added: "2026-12-17T10:00:00Z",
        yours: true,
        observedOn: "2026-12-17T10:00:00Z",
    };

    it("shows the first photo large, counted, with its source", () => {
        render(SpeciesCard, { card: battus });

        expect(screen.getByText("1 of 1")).toBeTruthy();
        const photo = screen.getByRole("img", {
            name: "Pipevine Swallowtail, from the catalog",
        });
        expect(photo.getAttribute("src")).toBe(
            `/photos/${battus.photos[0]?.photo}`,
        );
    });

    it("a thumbnail switches the large photo, and a naturalist’s own says so", async () => {
        render(SpeciesCard, {
            card: variant({
                photos: [...battus.photos, second],
                photoCount: 2,
            }),
        });

        await fireEvent.click(
            screen.getByRole("button", { name: "Show photo 2" }),
        );

        expect(screen.getByText("2 of 2")).toBeTruthy();
        expect(
            screen
                .getByRole("img", { name: "Your photo, 17 Dec 2026" })
                .getAttribute("src"),
        ).toBe(`/photos/${second.photo}`);
    });

    it("says how many it shows when the species has more", () => {
        render(SpeciesCard, { card: variant({ photoCount: 30 }) });

        expect(screen.getByText("· 1 of 30 shown")).toBeTruthy();
    });
});
