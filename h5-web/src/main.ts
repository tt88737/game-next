import { createApp } from 'vue';
import { createPinia } from 'pinia';
import Vant from 'vant';
import 'vant/lib/index.css';
import '@/styles/theme.css';
import App from './App.vue';
import { router } from './router';
import { refreshPublicConfig } from '@/shared/config/publicConfig';
import { hydrateCachedTheme } from '@/shared/theme/themeEngine';

hydrateCachedTheme();
void refreshPublicConfig();

const app = createApp(App);

app.use(createPinia());
app.use(router);
app.use(Vant);

app.mount('#app');
