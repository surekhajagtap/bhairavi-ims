package in.bhairavi.app.investment.application;

import java.util.UUID;

import in.bhairavi.app.files.FileAccessPolicy;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Saved investment notes (and other investment files) open only for users who may see the investment. */
@Component
class InvestmentFileAccess implements FileAccessPolicy {

    private final ObjectProvider<InvestmentService> investments;

    InvestmentFileAccess(ObjectProvider<InvestmentService> investments) {
        this.investments = investments;
    }

    @Override
    public String entityType() {
        return InvestmentService.ENTITY_TYPE;
    }

    @Override
    public boolean canView(AuthUser user, UUID entityId) {
        try {
            investments.getObject().get(user, entityId);
            return true;
        } catch (ApiException | org.springframework.security.access.AccessDeniedException e) {
            return false;
        }
    }
}
