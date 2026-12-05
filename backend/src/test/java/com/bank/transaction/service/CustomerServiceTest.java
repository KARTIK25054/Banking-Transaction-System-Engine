package com.bank.transaction.service;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.CustomerCreateRequest;
import com.bank.transaction.dto.CustomerResponse;
import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.DuplicateResourceException;
import com.bank.transaction.model.Customer;
import com.bank.transaction.model.RoleName;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.CustomerRepository;
import com.bank.transaction.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CustomerService Unit Tests")
class CustomerServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks
    private CustomerServiceImpl customerService;

    private User ownerUser;
    private Customer existingCustomer;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        ownerUser = TestDataFactory.user(1L, "customer_one", RoleName.CUSTOMER);
        existingCustomer = TestDataFactory.customer(10L, "CUST5001", ownerUser);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should create customer with generated customer number when email is unique")
    void createCustomer_UniqueEmail_SavesCustomer() {
        CustomerCreateRequest request = new CustomerCreateRequest("Priya", "Nair", "priya.nair@bank.test", "+919876543210", "Mumbai");
        request.setUserId(1L);

        when(customerRepository.existsByEmail("priya.nair@bank.test")).thenReturn(false);
        when(customerRepository.existsByCustomerNumber(anyString())).thenReturn(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(ownerUser));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer saved = inv.getArgument(0);
            saved.setId(55L);
            return saved;
        });

        CustomerResponse response = customerService.createCustomer(request);

        assertNotNull(response);
        assertEquals(55L, response.getId());
        assertEquals("priya.nair@bank.test", response.getEmail());
        assertNotNull(response.getCustomerNumber());
        verify(customerRepository).save(any(Customer.class));
    }

    @Test
    @DisplayName("Should throw DuplicateResourceException on duplicate customer email")
    void createCustomer_DuplicateEmail_ThrowsException() {
        CustomerCreateRequest request = new CustomerCreateRequest("Priya", "Nair", "dup@bank.test", "+919876543210", "Delhi");
        when(customerRepository.existsByEmail("dup@bank.test")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(request));
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw CustomerNotFoundException when customer number does not exist")
    void getCustomerByCustomerNumber_NotFound_ThrowsException() {
        when(customerRepository.findByCustomerNumberWithAccounts("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(CustomerNotFoundException.class, () -> customerService.getCustomerByCustomerNumber("UNKNOWN"));
    }

    @Test
    @DisplayName("Should deny customer reading another customer's profile via ownership guard")
    void getCustomerByCustomerNumber_OtherCustomer_ThrowsAccessDenied() {
        when(customerRepository.findByCustomerNumberWithAccounts("CUST5001")).thenReturn(Optional.of(existingCustomer));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("intruder_cust", "pw", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );

        assertThrows(AccessDeniedException.class, () -> customerService.getCustomerByCustomerNumber("CUST5001"));
    }

    @Test
    @DisplayName("Should permit teller staff to view customer profile")
    void getCustomerByCustomerNumber_TellerRole_Allowed() {
        when(customerRepository.findByCustomerNumberWithAccounts("CUST5001")).thenReturn(Optional.of(existingCustomer));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("teller_1", "pw", List.of(new SimpleGrantedAuthority("ROLE_TELLER")))
        );

        CustomerResponse response = assertDoesNotThrow(() -> customerService.getCustomerByCustomerNumber("CUST5001"));
        assertEquals("CUST5001", response.getCustomerNumber());
    }
}
