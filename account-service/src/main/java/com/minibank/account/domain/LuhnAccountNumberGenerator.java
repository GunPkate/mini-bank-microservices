package com.minibank.account.domain;

import com.minibank.account.domain.helper.AccountNumberGenerator;
import org.springframework.stereotype.Component;

@Component
public class LuhnAccountNumberGenerator implements AccountNumberGenerator {
    private final AccountRepo accountRepo;

    public LuhnAccountNumberGenerator(AccountRepo accountRepo) {
        this.accountRepo = accountRepo;
    }

    @Override
    public String next() {
        String base = String.format("%09d", accountRepo.nextAccountSequence());   // e.g. "100000001"
        return base + checkDigit(base);                                     // "1000000016"
    }

    static int checkDigit(String digits) {
        int sum = 0;
        boolean doubleIt = true;                    // start doubling from the rightmost digit
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return (10 - (sum % 10)) % 10;
    }

    public static boolean isValid(String accountNumber) {
        String base = accountNumber.substring(0, accountNumber.length() - 1);
        int last = accountNumber.charAt(accountNumber.length() - 1) - '0';
        return checkDigit(base) == last;
    }
}
