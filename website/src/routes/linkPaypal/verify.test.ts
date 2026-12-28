import { expect, test, vi } from 'vite-plus/test';
import { verifyPurchase } from './verify';

const id = 'RECEIPT12345';
const token = () => Response.json({ access_token: 'access' });
const missing = () => new Response(null, { status: 404 });
const capture = { id: 'CAPTURE12345', status: 'COMPLETED' };
const paid = {
  id,
  status: 'COMPLETED',
  purchase_units: [{ payments: { captures: [capture] } }],
};

function simulate(...responses: Response[]) {
  const request = vi.fn((_url: string, _init: RequestInit) => {
    const response = responses.shift();
    return response
      ? Promise.resolve(response)
      : Promise.reject(new Error('offline'));
  });
  return {
    request,
    verify: () => verifyPurchase(id, 'test', 'secret', request),
  };
}

test('credentials must be configured before making any requests', async () => {
  const { request } = simulate();
  for (const [client, secret] of [
    [undefined, undefined],
    [' ', 'secret'],
    ['client', ''],
  ]) {
    expect(await verifyPurchase(id, client, secret, request)).toMatchObject({
      verified: false,
    });
  }
  expect(request).not.toHaveBeenCalled();
});

test('completed sales and captured orders require matching identifiers', async () => {
  const sale = simulate(token(), Response.json({ id, state: 'completed' }));
  expect((await sale.verify()).verified).toBe(true);
  expect(sale.request).toHaveBeenCalledTimes(2);
  const order = simulate(token(), missing(), Response.json(paid));
  expect((await order.verify()).verified).toBe(true);
  expect(
    order.request.mock.calls.map(([url]) => new URL(url).pathname)
  ).toEqual([
    '/v1/oauth2/token',
    '/v1/payments/sale/' + id,
    '/v2/checkout/orders/' + id,
  ]);
  const [oauth, lookup] = order.request.mock.calls;
  expect(oauth[1].signal).toBeInstanceOf(AbortSignal);
  expect(lookup[1]).toMatchObject({
    headers: { Authorization: 'Bearer access' },
    redirect: 'error',
  });
  expect(lookup[1].signal).toBe(oauth[1].signal);
  for (const invalid of [
    { id, state: 'pending' },
    { id: 'different', state: 'completed' },
    {},
  ]) {
    expect(
      (await simulate(token(), Response.json(invalid)).verify()).verified
    ).toBe(false);
  }
});

test('a completed order alone cannot prove that payment succeeded', async () => {
  for (const invalid of [
    { ...paid, id: 'OTHER' },
    { ...paid, status: 'APPROVED' },
    { id, status: 'COMPLETED' },
    { ...paid, purchase_units: [] },
    { ...paid, purchase_units: [{ payments: { captures: [] } }] },
    {
      ...paid,
      purchase_units: [
        ...paid.purchase_units,
        { payments: { authorizations: [{}] } },
      ],
    },
    ...['DECLINED', 'REFUNDED', 'PARTIALLY_REFUNDED', 'PENDING', 'FAILED'].map(
      (status) => ({
        ...paid,
        purchase_units: [
          { payments: { captures: [capture, { id: 'another', status }] } },
        ],
      })
    ),
  ]) {
    expect(
      (await simulate(token(), missing(), Response.json(invalid)).verify())
        .verified
    ).toBe(false);
  }
});

test('malformed provider data, timeouts and outages never verify a purchase', async () => {
  for (const scenario of [
    simulate(),
    simulate(Response.json({})),
    simulate(Response.json({ access_token: ' ' })),
    simulate(new Response('invalid')),
    simulate(missing()),
    simulate(token(), missing(), missing()),
    simulate(token(), new Response(null, { status: 503 }), Response.json(paid)),
    simulate(token(), missing(), new Response('invalid')),
  ])
    expect((await scenario.verify()).verified).toBe(false);
});
