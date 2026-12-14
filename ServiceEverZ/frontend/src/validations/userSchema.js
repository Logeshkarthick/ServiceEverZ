import * as yup from 'yup';
 
export const createUserSchema = yup.object({
  firstName: yup.string().matches(/^[A-Za-z]+$/, 'Only letters allowed').min(2, 'Min 2 characters').required('First name is required'),
  lastName: yup.string().matches(/^[A-Za-z]+$/, 'Only letters allowed').min(2, 'Min 2 characters').required('Last name is required'),
  email: yup.string().email('Enter a valid email').required('Email is required'),
  departmentId: yup.mixed().required('Department is required'),
  designationId: yup.mixed().required('Designation is required'),
  locationId: yup.mixed().nullable().optional(),
  isTemporary: yup.boolean().default(false),
  accountExpiryDate: yup.string().nullable().when('isTemporary', {
    is: true,
    then: (schema) => schema.required('Expiry date/time is required for temporary users')
      .test('is-future', 'Expiry must be in the future', (v) => !v || new Date(v) > new Date()),
    otherwise: (schema) => schema.nullable().optional(),
  }),
});
 
export const editUserSchema = yup.object({
  firstName: yup.string().matches(/^[A-Za-z]+$/, 'Only letters').min(2).required('Required'),
  lastName: yup.string().matches(/^[A-Za-z]+$/, 'Only letters').min(2).required('Required'),
  departmentId: yup.mixed().required('Required'),
  designationId: yup.mixed().required('Required'),
  isTemporary: yup.boolean().default(false),
  accountExpiryDate: yup.string().nullable().when('isTemporary', {
    is: true,
    then: (schema) => schema.required('Expiry date/time is required for temporary users')
      .test('is-future', 'Expiry must be in the future', (v) => !v || new Date(v) > new Date()),
    otherwise: (schema) => schema.nullable().optional(),
  }),
});
 