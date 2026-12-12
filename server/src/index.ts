import { app } from './app.ts';
import { recordDemoTick, runWatcherTick } from './domain/watcher.ts';
import { withFetchContext } from './lib/http.ts';
import { sendFcmAlert } from './services/fcm.ts';

export { PlanStorage } from './storage/plan-storage.ts';

export default {
  fetch(request, env, ctx) {
    return app.fetch(request, { store: env.PLANS.getByName('exit-plan'), previewLimit: env.PREVIEW_LIMIT }, ctx);
  },
  async scheduled(controller, env) {
    const store = env.PLANS.getByName('exit-plan');
    await withFetchContext(() => runWatcherTick(store, {
      sendPushFn: sendFcmAlert,
      nowMs: controller.scheduledTime,
    }));
    await withFetchContext(() => recordDemoTick(store, controller.scheduledTime));
  },
} satisfies ExportedHandler<Env>;
