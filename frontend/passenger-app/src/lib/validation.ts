// The rules of docs/api/user-service.md, section 5. The server checks them again
// and has the last word. Every function returns a message, or '' when the value is fine.

const PHONE_PATTERN = /^(?:\+?88)?01[3-9]\d{8}$/
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export const PASSWORD_MIN_CHARACTERS = 8
export const PASSWORD_MAX_BYTES = 72

/** Spaces and dashes in a phone number are ignored (UC-28). */
export function normalizePhone(value: string): string {
  return value.replace(/[\s-]/g, '')
}

export function checkFullName(value: string): string {
  const length = [...value.trim()].length
  return length < 2 || length > 100 ? 'The name has 2 to 100 characters.' : ''
}

export function checkPhone(value: string): string {
  return PHONE_PATTERN.test(normalizePhone(value)) ? '' : 'Enter a Bangladesh mobile number, for example 01712345678.'
}

/** An empty email is fine: only the phone is required in this form. */
export function checkEmail(value: string): string {
  const trimmed = value.trim()
  if (trimmed === '') return ''
  return trimmed.length > 254 || !EMAIL_PATTERN.test(trimmed)
    ? 'Enter an email address like name@example.com, or leave it empty.'
    : ''
}

export function checkPassword(password: string, phone: string, email: string): string {
  if ([...password].length < PASSWORD_MIN_CHARACTERS) return 'The password needs at least 8 characters.'
  if (new TextEncoder().encode(password).length > PASSWORD_MAX_BYTES) {
    return 'The password is too long. The limit is 72 bytes, and a Bengali letter takes 3.'
  }
  const lowered = password.trim().toLowerCase()
  if (lowered === normalizePhone(phone) || lowered === email.trim().toLowerCase()) {
    return 'The password must not be your phone number or email.'
  }
  return ''
}
