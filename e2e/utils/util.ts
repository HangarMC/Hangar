import { locate } from "codeceptjs";

import { TOTP } from "totp-generator";
import { jwtDecode } from "jwt-decode";
import { expect } from "chai";

const { I } = inject();

export default class Util {
    url = process.env.BROWSERSTACK_LOCAL === "true" ? "https://localhost:3333" : "https://hangar.papermc.dev";
    jwt?: string = null;

    public openHangarPage(path: string) {
        I.amOnPage(this.url + path);
        I.waitForFunction(() => window["hangarLoaded"]);
    }

    public async browserStackStatus(passed: boolean, reason: string) {
        if (process.env.BROWSERSTACK_DEV === "true") return;
        await I.executeScript(
            `browserstack_executor: {"action": "setSessionStatus", "arguments": {"status":"${passed ? "passed" : "failed"}","reason": "${reason}"}}`,
        );
    }

    public async login(admin?: boolean) {
        this.openHangarPage("/auth/login?returnUrl=/?done");
        I.fillField("input[name='username']", admin ? "e2e_admin" : "e2e_user");
        I.fillField("input[name='password']", process.env.E2E_PASSWORD);
        I.click(locate("button").withText("Login"));
        I.waitForText("Use totp");
        const totp = await TOTP.generate(process.env.E2E_TOTP_SECRET);
        I.fillField("input", totp.otp);
        I.click("Use totp");
        I.waitInUrl("/?done");
        I.waitForElement("input[name='query']");
    }

    public randomNumber(max: number = 1000) {
        return Math.abs(Math.floor(Math.random() * max));
    }

    public async getJwt() {
        if (this.validateToken(this.jwt)) {
            return this.jwt;
        }

        const result = await fetch(this.url + "/api/v1/authenticate?apiKey=" + process.env.E2E_API_KEY, {
            method: "POST",
        });
        const json = await result.json();
        if (result.status != 200) {
            console.log(json);
        }
        expect(result.status, "JWT Authentication should return status 200").to.equal(200);
        expect(json.token, "JWT Authentication should return a jwt").to.be.ok;
        this.jwt = json.token;
        return this.jwt;
    }

    validateToken(token: unknown): token is string {
        if (!token || typeof token !== "string") {
            return false;
        }
        const decoded = jwtDecode(token);
        if (!decoded.exp) {
            return false;
        }
        return decoded.exp * 1000 > Date.now() - 10 * 1000; // check against 10 seconds earlier to mitigate tokens expiring mid-request
    }

    public async deleteProject(name: string) {
        const result = await fetch(this.url + "/api/internal/projects/project/" + name + "/manage/hardDelete", {
            method: "POST",
            headers: { Authorization: "Bearer " + (await this.getJwt()), "Content-Type": "application/json" },
            body: JSON.stringify({ content: "E2E" }),
        });
        if (result.status != 204) {
            console.log(await result.text());
        }
        await I.expectEqual(result.status, 204, "project deletion to return 204");
    }

    public async deleteOrg(name: string) {
        const result = await fetch(this.url + "/api/internal/organizations/org/" + name + "/delete", {
            method: "POST",
            headers: { Authorization: "Bearer " + (await this.getJwt()), "Content-Type": "application/json" },
            body: JSON.stringify({ content: "E2E" }),
        });
        if (result.status != 200) {
            console.log(await result.text());
        }
        await I.expectEqual(result.status, 200, "org deletion to return 200");
    }

    public async deleteVersion(name: string, project: string) {
        const result = await fetch(this.url + "/api/internal/versions/version/" + project + "/" + name + "/hardDelete", {
            method: "POST",
            headers: { Authorization: "Bearer " + (await this.getJwt()), "Content-Type": "application/json" },
            body: JSON.stringify({ content: "E2E" }),
        });
        if (result.status != 200) {
            console.log(await result.text());
        }
        await I.expectEqual(result.status, 200, "version deletion to return 200");
    }

    public async deleteChannel(project: string, channel: string) {
        const result = await fetch(this.url + "/api/internal/channels/" + project + "/delete" + channel, {
            method: "POST",
            headers: { Authorization: "Bearer " + (await this.getJwt()), "Content-Type": "application/json" },
        });
        if (result.status != 200) {
            console.log(await result.text());
        }
        await I.expectEqual(result.status, 200, "channel deletion to return 200");
    }

    public async createProject(project: string, owner_id: number) {
        const result = await fetch(this.url + "/api/internal/projects/create", {
            method: "POST",
            headers: { Authorization: "Bearer " + (await this.getJwt()), "Content-Type": "application/json" },
            body: JSON.stringify({
                category: "admin_tools",
                settings: { license: { type: "Unspecified" }, donation: {}, keywords: [], links: [], tags: [] },
                ownerId: owner_id,
                name: project,
                description: "E2E Test Project",
                pageContent: "# " + project + "  \nWelcome to your new project!",
            }),
        });
        if (result.status != 200) {
            console.log(await result.text());
        }
        await I.expectEqual(result.status, 200, "project creation to return 200");
    }
}
