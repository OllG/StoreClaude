import { AbstractControl, ValidationErrors } from '@angular/forms';
import { Role } from '../core/models';

/** Same rules as the server (PasswordPolicy), which has the final word. */
const minLength = (role: Role) => (role === 'CUSTOMER' ? 8 : 12);

/** Mixed characters are required of staff only. */
export const passwordRules = (role: Role) =>
  role === 'CUSTOMER'
    ? `At least ${minLength(role)} characters.`
    : `At least ${minLength(role)} characters, with a lowercase letter, a capital letter and a digit.`;

export const isStrongPassword = (password: string, role: Role) =>
  [...password].length >= minLength(role) &&
  (role === 'CUSTOMER' || (/\p{Ll}/u.test(password) && /\p{Lu}/u.test(password) && /\p{Nd}/u.test(password)));

export const passwordValidator =
  (role: Role) =>
  (c: AbstractControl<string>): ValidationErrors | null =>
    isStrongPassword(c.value, role) ? null : { password: true };
