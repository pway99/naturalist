import { loadInsectOrders } from '#lib/api/index.ts';
import type { PageLoad } from './$types';

export const load: PageLoad = ({ url, fetch }) => ({
	orders: loadInsectOrders(0, fetch),
	picked: url.searchParams.get('order')
});
