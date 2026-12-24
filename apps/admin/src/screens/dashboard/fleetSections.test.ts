import { describe, expect, it } from "vitest";
import { fleetSections } from "./fleetSections";
import { rightsOf } from "../../../test-rights";

describe("fleetSections", () => {
  it("opens every section for an admin and a status strip for staff with no subtype", () => {
    expect(fleetSections({ accountType: "admin", subtypes: ["sales"] }).money).toBe(true);
    expect(fleetSections({ accountType: "staff", subtypes: [] })).toMatchObject({
      status: true,
      money: false,
      growth: false,
    });
  });

  it("follows each staff subtype", () => {
    expect(
      fleetSections({ accountType: "staff", subtypes: ["finance"], rights: rightsOf("finance") }),
    ).toMatchObject({
      status: true,
      money: true,
      support: false,
    });
    expect(
      fleetSections({ accountType: "staff", subtypes: ["support"], rights: rightsOf("support") }),
    ).toMatchObject({
      support: true,
      money: false,
    });
    expect(fleetSections({ accountType: "staff", subtypes: ["sales"] })).toMatchObject({
      growth: true,
      status: false,
      clinical: false,
    });
    expect(
      fleetSections({
        accountType: "staff",
        subtypes: ["compliance"],
        rights: rightsOf("compliance"),
      }),
    ).toMatchObject({
      compliance: true,
      money: true,
      status: true,
    });
    expect(fleetSections({ accountType: "staff", subtypes: ["pharmacist"] })).toMatchObject({
      clinical: true,
      growth: true,
      status: false,
    });
    expect(fleetSections({ accountType: "staff", subtypes: ["other"] })).toEqual({
      status: false,
      money: false,
      support: false,
      growth: false,
      compliance: false,
      clinical: false,
    });
  });
});
