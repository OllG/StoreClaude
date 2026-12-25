import { AbstractControl, ValidationErrors } from '@angular/forms';
import { Role } from '../core/models';

/** Same rules as the server (PasswordPolicy), which has the final word. */
const minLength = (role: Role) => (role === 'CUSTOMER' ? 8 : 12);

export const passwordRules = (role: Role) =>
  `At least ${minLength(role)} characters, with a lowercase letter, a capital letter and a digit.`;

export const isStrongPassword = (password: string, role: Role) =>
  [...password].length >= minLength(role) &&
  /\p{Ll}/u.test(password) &&
  /\p{Lu}/u.test(password) &&
  /\p{Nd}/u.test(password);

export const passwordValidator =
  (role: Role) =>
  (c: AbstractControl<string>): ValidationErrors | null =>
    isStrongPassword(c.value, role) ? null : { password: true };
