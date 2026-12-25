import { isStrongPassword } from './password';

describe('isStrongPassword', () => {
  it('needs only 8 characters for customers', () => {
    expect(isStrongPassword('seven77', 'CUSTOMER')).toBe(false);
    expect(isStrongPassword('alllower', 'CUSTOMER')).toBe(true);
  });
  it('needs 12 characters for staff', () => {
    expect(isStrongPassword('Eleven-ch1x', 'EMPLOYEE')).toBe(false);
    expect(isStrongPassword('Twelve-chr1x', 'EMPLOYEE')).toBe(true);
    expect(isStrongPassword('twelve-lowercase', 'EMPLOYEE')).toBe(false);
  });
});
