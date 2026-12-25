import { isStrongPassword } from './password';

describe('isStrongPassword', () => {
  it('needs length, both cases and a digit', () => {
    for (const weak of ['Short1a', 'alllower1', 'ALLUPPER1', 'NoDigitsHere']) expect(isStrongPassword(weak, 'CUSTOMER')).toBe(false);
    expect(isStrongPassword('Eight1ch', 'CUSTOMER')).toBe(true);
  });
  it('needs 12 characters for staff', () => {
    expect(isStrongPassword('Eleven-ch1x', 'EMPLOYEE')).toBe(false);
    expect(isStrongPassword('Twelve-chr1x', 'EMPLOYEE')).toBe(true);
  });
});
