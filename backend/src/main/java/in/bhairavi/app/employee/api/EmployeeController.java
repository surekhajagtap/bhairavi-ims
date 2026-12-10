package in.bhairavi.app.employee.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.employee.api.EmployeeDtos.CreateEmployeeRequest;
import in.bhairavi.app.employee.api.EmployeeDtos.EmployeeResponse;
import in.bhairavi.app.employee.api.EmployeeDtos.UpdateEmployeeRequest;
import in.bhairavi.app.employee.application.EmployeeService;
import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Employees")
class EmployeeController {

    private final EmployeeService employees;

    EmployeeController(EmployeeService employees) {
        this.employees = employees;
    }

    @Operation(summary = "Employees (everyone except the Super Admin); salary only with EMPLOYEE:SALARY_VIEW (EMP-03)")
    @GetMapping("/employees")
    @PreAuthorize("hasAuthority('EMPLOYEE:VIEW')")
    List<EmployeeResponse> list() {
        AuthUser actor = CurrentUser.require();
        return employees.list().stream().map(e -> EmployeeResponse.of(e, actor)).toList();
    }

    @Operation(summary = "Create an employee: login with the role's default rights + profile (EMP-01)")
    @PostMapping("/employees")
    @PreAuthorize("hasAuthority('EMPLOYEE:CREATE')")
    ResponseEntity<EmployeeResponse> create(@Valid @RequestBody CreateEmployeeRequest req) {
        AuthUser actor = CurrentUser.require();
        EmployeeService.Employee e = employees.create(actor, req.login(), req.profile());
        return ResponseEntity.created(URI.create("/api/v1/employees/" + e.user().id()))
                .body(EmployeeResponse.of(e, actor));
    }

    @GetMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('EMPLOYEE:VIEW')")
    EmployeeResponse get(@PathVariable UUID id) {
        return EmployeeResponse.of(employees.get(id), CurrentUser.require());
    }

    @PatchMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('EMPLOYEE:EDIT')")
    EmployeeResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEmployeeRequest req) {
        AuthUser actor = CurrentUser.require();
        return EmployeeResponse.of(employees.update(actor, id, req.name(), req.mobile(), req.email(), req.reportsTo(),
                req.profile()), actor);
    }

    @Operation(summary = "My own details and salary (EMP-02)")
    @GetMapping("/me/employee")
    @PreAuthorize("isAuthenticated()")
    EmployeeResponse me() {
        AuthUser actor = CurrentUser.require();
        return EmployeeResponse.of(employees.me(actor), actor);
    }

    @GetMapping("/employees/{id}/documents")
    @PreAuthorize("hasAuthority('EMPLOYEE:VIEW')")
    List<FileInfo> documents(@PathVariable UUID id) {
        return employees.documents(id);
    }

    @Operation(summary = "Upload a document (AADHAAR, PAN, PHOTO, OTHER); a PHOTO becomes the profile photo")
    @PostMapping(path = "/employees/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('EMPLOYEE:EDIT') and hasAuthority('FILE:UPLOAD')")
    ResponseEntity<FileInfo> upload(@PathVariable UUID id, @RequestParam String docType,
            @RequestPart("file") MultipartFile file) {
        FileInfo info = employees.uploadDocument(id, docType, file);
        return ResponseEntity.created(URI.create("/api/v1/files/" + info.id())).body(info);
    }
}
