package in.bhairavi.app.investment.api;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.investment.application.NoteTemplates;
import in.bhairavi.app.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/note-templates")
@Tag(name = "Investment note wording")
class NoteTemplateController {

    record WordingRequest(@NotBlank @Size(max = 2000) String body) {
    }

    private final NoteTemplates templates;

    NoteTemplateController(NoteTemplates templates) {
        this.templates = templates;
    }

    @Operation(summary = "The note wording with its {{placeholders}} (INVT-06)")
    @GetMapping
    @PreAuthorize("hasAuthority('SETTINGS:VIEW')")
    List<NoteTemplates.Template> list() {
        return templates.list();
    }

    @Operation(summary = "Change one wording (Super Admin); old and new text go to the activity log")
    @PutMapping("/{key}/{language}")
    @PreAuthorize("hasAuthority('SETTINGS:EDIT')")
    NoteTemplates.Template update(@PathVariable String key, @PathVariable String language,
            @Valid @RequestBody WordingRequest r) {
        return templates.update(key, language, r.body(), CurrentUser.require().userId());
    }
}
