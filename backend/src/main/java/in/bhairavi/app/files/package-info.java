/**
 * File storage (TRD section 2 Files): uploads to S3 (Mumbai, private) or a local folder in dev,
 * metadata in {@code stored_file}, short-lived download links. Document versions per entity and type (INVR-03).
 */
@org.springframework.modulith.ApplicationModule(displayName = "Files")
package in.bhairavi.app.files;
