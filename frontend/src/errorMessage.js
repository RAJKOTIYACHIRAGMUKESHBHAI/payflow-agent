export function getApiErrorMessage(error, fallback = 'Something went wrong. Please try again.') {
  return (
    error?.response?.data?.message ||
    error?.response?.data?.error ||
    error?.data?.message ||
    error?.details?.message ||
    error?.details?.error ||
    error?.message ||
    fallback
  )
}
