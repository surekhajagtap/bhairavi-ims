/**
 * Shared kernel: money, ids, time, errors, request context, persistence base classes and the audit hook.
 * Open to every module (TRD section 3). Holds no business rules of any one module.
 */
@org.springframework.modulith.ApplicationModule(type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package in.bhairavi.app.shared;
