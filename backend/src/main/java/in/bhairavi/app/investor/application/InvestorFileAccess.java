package in.bhairavi.app.investor.application;

import java.util.UUID;

import in.bhairavi.app.files.FileAccessPolicy;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.shared.security.AuthUser;
import org.springframework.stereotype.Component;

/** Investor documents can be opened only by users who may see the investor (OWN / TEAM / ALL). */
@Component
class InvestorFileAccess implements FileAccessPolicy {

    private final InvestorFacade investors;

    InvestorFileAccess(InvestorFacade investors) {
        this.investors = investors;
    }

    @Override
    public String entityType() {
        return InvestorService.ENTITY_TYPE;
    }

    @Override
    public boolean canView(AuthUser user, UUID entityId) {
        return investors.findVisible(user, entityId).isPresent();
    }
}
