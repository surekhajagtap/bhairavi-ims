package in.bhairavi.app.employee.application;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import in.bhairavi.app.employee.domain.EmployeeDocType;
import in.bhairavi.app.employee.domain.EmployeeProfile;
import in.bhairavi.app.employee.infra.EmployeeProfileRepository;
import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.files.FilesFacade;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.NewLogin;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Employees (EMP-01..03): a staff login plus profile. The Super Admin (owner) has no employee record. Creating an
 * employee creates the login with the identity module's rules (who may create which role).
 */
@Service
public class EmployeeService {

    public static final String ENTITY_TYPE = "EMPLOYEE";
    public static final String EMPLOYEE_NOT_FOUND = "EMPLOYEE_NOT_FOUND";
    public static final String SALARY_INVALID = "SALARY_INVALID";
    public static final String DOC_TYPE_INVALID = "EMPLOYEE_DOC_TYPE_INVALID";
    static final String SALARY_VIEW = "EMPLOYEE:SALARY_VIEW";

    /** A login with its profile (profile may be empty for users created on the Users screen). */
    public record Employee(UserSummary user, EmployeeProfile profile) {
    }

    /** Profile fields as entered. */
    public record ProfileInput(LocalDate joiningDate, Long salary, String address) {
    }

    private final EmployeeProfileRepository profiles;
    private final IdentityFacade identity;
    private final FilesFacade files;

    EmployeeService(EmployeeProfileRepository profiles, IdentityFacade identity, FilesFacade files) {
        this.profiles = profiles;
        this.identity = identity;
        this.files = files;
    }

    /** EMP-03: everyone except the Super Admin, by name. */
    @Transactional(readOnly = true)
    public List<Employee> list() {
        Map<UUID, EmployeeProfile> byUser = profiles.findAll().stream()
                .collect(Collectors.toMap(EmployeeProfile::getUserId, Function.identity()));
        return identity.listUsers().stream()
                .filter(u -> !"SUPER_ADMIN".equals(u.role()))
                .sorted(Comparator.comparing(UserSummary::name, String.CASE_INSENSITIVE_ORDER))
                .map(u -> new Employee(u, byUser.get(u.id())))
                .toList();
    }

    /** EMP-01: login (with role default rights) and profile in one step. */
    @Transactional
    public Employee create(AuthUser actor, NewLogin login, ProfileInput profile) {
        validate(profile);
        UUID userId = identity.createLogin(actor, login);
        EmployeeProfile p = new EmployeeProfile(userId);
        p.update(profile.joiningDate(), profile.salary(), trim(profile.address()));
        profiles.save(p);
        return get(userId);
    }

    @Transactional
    public Employee update(AuthUser actor, UUID userId, String name, String mobile, String email, UUID reportsTo,
            ProfileInput profile) {
        validate(profile);
        get(userId); // exists and is not the owner
        identity.updateLogin(actor, userId, name, mobile, email, reportsTo);
        EmployeeProfile p = profiles.findByUserId(userId).orElseGet(() -> profiles.save(new EmployeeProfile(userId)));
        // Someone who cannot see salaries cannot change them either: the stored salary is kept.
        Long salary = canSeeSalary(actor, userId) ? profile.salary() : p.getSalary();
        p.update(profile.joiningDate(), salary, trim(profile.address()));
        return get(userId);
    }

    @Transactional(readOnly = true)
    public Employee get(UUID userId) {
        UserSummary user = identity.findUser(userId).filter(u -> !"SUPER_ADMIN".equals(u.role()))
                .orElseThrow(() -> ApiException.notFound(EMPLOYEE_NOT_FOUND, "Employee not found."));
        return new Employee(user, profiles.findByUserId(userId).orElse(null));
    }

    /** EMP-02: the logged-in person's own details, including their own salary. */
    @Transactional(readOnly = true)
    public Employee me(AuthUser actor) {
        UserSummary user = identity.findUser(actor.userId())
                .orElseThrow(() -> ApiException.notFound(EMPLOYEE_NOT_FOUND, "Employee not found."));
        return new Employee(user, profiles.findByUserId(actor.userId()).orElse(null));
    }

    /** Documents with versions; a PHOTO also becomes the profile photo. */
    @Transactional
    public FileInfo uploadDocument(UUID userId, String docType, MultipartFile file) {
        get(userId);
        EmployeeDocType type = docType(docType);
        FileInfo info = files.uploadFor(file, ENTITY_TYPE, userId, type.name());
        if (type == EmployeeDocType.PHOTO) {
            EmployeeProfile p = profiles.findByUserId(userId).orElseGet(() -> profiles.save(new EmployeeProfile(userId)));
            p.photo(info.id());
        }
        return info;
    }

    @Transactional(readOnly = true)
    public List<FileInfo> documents(UUID userId) {
        get(userId);
        return files.listFor(ENTITY_TYPE, userId);
    }

    public static boolean canSeeSalary(AuthUser actor, UUID employeeId) {
        return actor.has(SALARY_VIEW) || actor.userId().equals(employeeId);
    }

    private static void validate(ProfileInput p) {
        if (p.salary() != null && p.salary() < 0) {
            throw ApiException.badRequest(SALARY_INVALID, "Salary cannot be negative.");
        }
    }

    private static EmployeeDocType docType(String raw) {
        String code = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(EmployeeDocType.values()).filter(t -> t.name().equals(code)).findFirst()
                .orElseThrow(() -> ApiException.badRequest(DOC_TYPE_INVALID,
                        "Document type must be one of " + Arrays.toString(EmployeeDocType.values()) + "."));
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
