import { HttpErrorResponse } from '@angular/common/http';
import { toApiError } from '../core/interceptors';
import { ApiError } from '../core/models';

export const apiError = (e: unknown): ApiError =>
  e instanceof HttpErrorResponse ? toApiError(e) : { status: 0, code: 'ERROR', message: 'Unexpected error' };
