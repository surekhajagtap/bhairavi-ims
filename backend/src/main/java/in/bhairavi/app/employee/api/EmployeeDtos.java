package in.bhairavi.app.employee.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.employee.application.EmployeeService;
import in.bhairavi.app.employee.domain.EmployeeProfile;
import in.bhairavi.app.identity.NewLogin;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.media.Schema;

/** Salary is a monthly amount in paise (₹25,000 = 2500000). */
final class EmployeeDtos {

    private EmployeeDtos() {
    }

    record CreateEmployeeRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String mobile,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank String role,
            UUID reportsTo,
            @NotBlank @Size(min = 8, max = 200) String password,
            LocalDate joiningDate,
            @PositiveOrZero Long salary,
            @Size(max = 1000) String address) {

        NewLogin login() {
            return new NewLogin(name, mobile, email, role, reportsTo, password);
        }

        EmployeeService.ProfileInput profile() {
            return new EmployeeService.ProfileInput(joiningDate, salary, address);
        }
    }

    record UpdateEmployeeRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String mobile,
            @NotBlank @Email @Size(max = 254) String email,
            UUID reportsTo,
            LocalDate joiningDate,
            @PositiveOrZero Long salary,
            @Size(max = 1000) String address) {

        EmployeeService.ProfileInput profile() {
            return new EmployeeService.ProfileInput(joiningDate, salary, address);
        }
    }

    @Schema(description = "salary is null unless the caller holds EMPLOYEE:SALARY_VIEW or it is their own record "
            + "(salaryVisible)")
    record EmployeeResponse(UUID id, String name, String role, String mobile, String email, UUID reportsTo,
            boolean active, Instant lastLoginAt, LocalDate joiningDate, Long salary, boolean salaryVisible,
            String address, UUID photoFileId) {

        static EmployeeResponse of(EmployeeService.Employee e, AuthUser actor) {
            UserSummary u = e.user();
            EmployeeProfile p = e.profile();
            boolean salary = EmployeeService.canSeeSalary(actor, u.id());
            return new EmployeeResponse(u.id(), u.name(), u.role(), u.mobile(), u.email(), u.reportsTo(), u.active(),
                    u.lastLoginAt(), p == null ? null : p.getJoiningDate(),
                    salary && p != null ? p.getSalary() : null, salary, p == null ? null : p.getAddress(),
                    p == null ? null : p.getPhotoFileId());
        }
    }

}
