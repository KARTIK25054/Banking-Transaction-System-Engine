package com.bank.transaction.security;

import com.bank.transaction.model.Account;
import com.bank.transaction.model.Customer;
import com.bank.transaction.model.Loan;
import com.bank.transaction.model.Transaction;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Shared resource ownership guard enforcing horizontal customer-to-customer isolation
 * whenever an authenticated CUSTOMER invokes core banking endpoints directly.
 */
@Component
public class CustomerOwnershipGuard {

    private static final Set<String> STAFF_AUTHORITIES = Set.of(
            "ROLE_ADMIN", "ROLE_TELLER", "ROLE_LOAN_OFFICER",
            "ROLE_BRANCH_MANAGER", "ROLE_BANK_MANAGER", "ROLE_RISK_ANALYST", "ROLE_AUDITOR"
    );

    public Authentication getRestrictedCustomerAuth() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        boolean hasCustomer = false;
        for (GrantedAuthority ga : auth.getAuthorities()) {
            String authority = ga.getAuthority();
            if (STAFF_AUTHORITIES.contains(authority)) {
                return null;
            }
            if ("ROLE_CUSTOMER".equals(authority)) {
                hasCustomer = true;
            }
        }
        return hasCustomer ? auth : null;
    }

    public void assertCustomerOwnership(Customer customer) {
        Authentication auth = getRestrictedCustomerAuth();
        if (auth == null) {
            return;
        }
        String owner = (customer != null && customer.getUser() != null) ? customer.getUser().getUsername() : null;
        if (owner == null || !owner.equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Access denied: You may only access your own customer profile and accounts.");
        }
    }

    public void assertAccountOwnership(Account account) {
        Authentication auth = getRestrictedCustomerAuth();
        if (auth == null) {
            return;
        }
        String owner = (account != null && account.getCustomer() != null && account.getCustomer().getUser() != null)
                ? account.getCustomer().getUser().getUsername() : null;
        if (owner == null || !owner.equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Access denied: You may only view or transact on accounts owned by your profile.");
        }
    }

    public void assertTransactionVisibility(Transaction tx) {
        Authentication auth = getRestrictedCustomerAuth();
        if (auth == null) {
            return;
        }
        String caller = auth.getName();
        boolean ownsSource = tx.getSourceAccount() != null
                && tx.getSourceAccount().getCustomer() != null
                && tx.getSourceAccount().getCustomer().getUser() != null
                && caller.equalsIgnoreCase(tx.getSourceAccount().getCustomer().getUser().getUsername());
        boolean ownsDest = tx.getDestinationAccount() != null
                && tx.getDestinationAccount().getCustomer() != null
                && tx.getDestinationAccount().getCustomer().getUser() != null
                && caller.equalsIgnoreCase(tx.getDestinationAccount().getCustomer().getUser().getUsername());
        if (!ownsSource && !ownsDest) {
            throw new AccessDeniedException("Access denied: You may only view transactions belonging to your accounts.");
        }
    }

    public void assertLoanOwnership(Loan loan) {
        Authentication auth = getRestrictedCustomerAuth();
        if (auth == null) {
            return;
        }
        String owner = (loan != null && loan.getCustomer() != null && loan.getCustomer().getUser() != null)
                ? loan.getCustomer().getUser().getUsername() : null;
        if (owner == null || !owner.equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Access denied: You may only access your own loan applications and schedules.");
        }
    }
}
