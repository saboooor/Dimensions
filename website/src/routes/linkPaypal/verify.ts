import { z } from '@qwik.dev/router';

const base = 'https://api-m.paypal.com';
const unavailable = {
  verified: false,
  message:
    'PayPal verification is temporarily unavailable. Please try again later.',
} as const;
const unverified = {
  verified: false,
  message:
    'Could not confirm a completed payment. Check your receipt and try again.',
} as const;

const sale = z.object({ id: z.string(), state: z.literal('completed') });
const capture = z.object({
  id: z.string().min(1),
  status: z.literal('COMPLETED'),
});
const order = z.object({
  id: z.string(),
  status: z.literal('COMPLETED'),
  // A completed order can contain only an authorization or a declined capture.
  purchase_units: z
    .array(
      z.object({
        payments: z.object({ captures: z.array(capture).min(1) }),
      })
    )
    .min(1),
});

type RequestPayment = (url: string, init: RequestInit) => Promise<Response>;

export async function verifyPurchase(
  transactionId: string,
  clientId: string | undefined,
  clientSecret: string | undefined,
  request: RequestPayment = fetch
) {
  if (!clientId?.trim() || !clientSecret?.trim()) return unavailable;
  try {
    const signal = AbortSignal.timeout(10000);
    const auth = Buffer.from(clientId + ':' + clientSecret).toString('base64');
    const tokenResponse = await request(base + '/v1/oauth2/token', {
      method: 'POST',
      signal,
      redirect: 'error',
      headers: {
        Authorization: 'Basic ' + auth,
        'Content-Type': 'application/x-www-form-urlencoded',
      },
      body: 'grant_type=client_credentials',
    });
    if (!tokenResponse.ok) return unavailable;
    const token = z
      .object({ access_token: z.string().trim().min(1) })
      .safeParse(await tokenResponse.json());
    if (!token.success) return unavailable;
    const lookup = (path: string) =>
      request(base + path + encodeURIComponent(transactionId), {
        signal,
        redirect: 'error',
        headers: { Authorization: 'Bearer ' + token.data.access_token },
      });

    const saleResponse = await lookup('/v1/payments/sale/');
    if (saleResponse.ok) {
      const result = sale.safeParse(await saleResponse.json());
      if (!result.success || result.data.id !== transactionId)
        return unverified;
    } else {
      if (saleResponse.status === 429 || saleResponse.status >= 500)
        return unavailable;
      const orderResponse = await lookup('/v2/checkout/orders/');
      if (!orderResponse.ok)
        return orderResponse.status === 404 ? unverified : unavailable;
      const result = order.safeParse(await orderResponse.json());
      if (!result.success || result.data.id !== transactionId)
        return unverified;
    }
    return { verified: true } as const;
  } catch {
    // Do not log response bodies, payment identifiers or authorization headers.
    return unavailable;
  }
}
