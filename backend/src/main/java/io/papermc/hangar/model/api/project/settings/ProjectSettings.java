package io.papermc.hangar.model.api.project.settings;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.core.type.TypeReference;
import io.papermc.hangar.controller.validations.Validate;
import io.papermc.hangar.db.customtypes.JSONB;
import io.swagger.v3.oas.annotations.media.Schema;
import io.papermc.hangar.model.api.project.ProjectDonationSettings;
import io.papermc.hangar.model.api.project.ProjectLicense;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Collection;
import java.util.List;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.jdbi.v3.core.mapper.Nested;
import org.jdbi.v3.core.mapper.reflect.JdbiConstructor;

public class ProjectSettings {

    // @el(root: List<String>)
    private final @NotNull @Validate(SpEL = "@validate.max(#root, 4)", message = "Too many link sections") List<@Valid LinkSection> links;
    // @el(root: Collection<String>)
    private final @NotNull @Validate(SpEL = "@validate.max(#root, @'hangar-io.papermc.hangar.config.hangar.HangarConfig'.projects.maxTags)", message = "project.new.error.tooManyTags") Collection<Tag> tags;
    private final @Valid ProjectLicense license;

    // @el(root: Collection<String>)
    private final @NotNull @Validate(SpEL = "@validate.max(#root, @'hangar-io.papermc.hangar.config.hangar.HangarConfig'.projects.maxKeywords)", message = "project.new.error.tooManyKeywords") Collection<String> keywords;

    // @el(root: String)
    private final @Validate(SpEL = "@validate.max(#root, @'hangar-io.papermc.hangar.config.hangar.HangarConfig'.projects.maxSponsorsLen)", message = "project.new.error.tooLongSponsors") @Nullable String sponsors;

    @Schema(description = "Whether the project is reachable by link but left out of search, the homepage and profiles")
    private final boolean unlisted;

    @JdbiConstructor
    public ProjectSettings(final JSONB links, final List<Tag> tags, @Nested("license") final ProjectLicense license, final Collection<String> keywords, final @Nullable String sponsors, final boolean unlisted) {
        this.links = links.get(new TypeReference<>() {
        });
        this.tags = tags;
        this.license = license;
        this.keywords = keywords;
        this.sponsors = sponsors;
        this.unlisted = unlisted;
    }

    @JsonCreator
    public ProjectSettings(@Nested("links") final List<LinkSection> links, final Collection<Tag> tags, @Nested("license") final ProjectLicense license, final Collection<String> keywords, final @Nullable String sponsors, final boolean unlisted) {
        this.links = links;
        this.tags = tags;
        this.license = license;
        this.keywords = keywords;
        this.sponsors = sponsors;
        this.unlisted = unlisted;
    }

    public List<LinkSection> getLinks() {
        return this.links;
    }

    public ProjectLicense getLicense() {
        return this.license;
    }

    public Collection<Tag> getTags() {
        return this.tags;
    }

    @Deprecated
    public ProjectDonationSettings getDonation() {
        return new ProjectDonationSettings(false, "");
    }

    public Collection<String> getKeywords() {
        return this.keywords;
    }

    public @Nullable String getSponsors() {
        return this.sponsors;
    }

    public boolean isUnlisted() {
        return this.unlisted;
    }

    @Override
    public String toString() {
        return "ProjectSettings{" +
            "links=" + this.links +
            ", tags=" + this.tags +
            ", license=" + this.license +
            ", keywords=" + this.keywords +
            ", sponsors='" + this.sponsors + '\'' +
            '}';
    }
}
