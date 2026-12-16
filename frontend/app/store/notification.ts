export interface Notification {
  color?: string;
  timeout?: number;
  message: string;
  clearable: boolean;
  addedAt: number;
  key?: string;
  paused?: boolean;
}

const defaultTimeout = 3500;
const errorTimeout = 6000;
export const useNotificationStore = defineStore("notification", () => {
  const notifications = ref<Set<Notification>>(new Set<Notification>());
  const dialogs = shallowRef<HTMLDialogElement[]>([]);
  const activeDialog = computed(() => dialogs.value.at(-1));

  function openDialog(dialog: HTMLDialogElement) {
    dialogs.value = [...dialogs.value.filter((openDialog) => openDialog !== dialog), dialog];
  }

  function closeDialog(dialog: HTMLDialogElement) {
    dialogs.value = dialogs.value.filter((openDialog) => openDialog !== dialog);
  }

  async function show(notification: Notification) {
    notifications.value.add(notification);
  }

  async function success(message: string, clearable = true, timeout = defaultTimeout) {
    await show({ message, color: "green", clearable, timeout, addedAt: Date.now() });
  }

  async function error(message: string, clearable = true, timeout = errorTimeout) {
    await show({ message, color: "red", clearable, timeout, addedAt: Date.now() });
  }

  async function fromError(i18n: any, error: any, clearable = true, timeout = errorTimeout) {
    let message = error;
    if (error.response?.data?.detail) {
      message = i18n.t(error.response.data.detail);
    } else if (error.response?.data?.message) {
      message = i18n.t(error.response.data.message, ...(error.response.data.messageArgs || []));
    }
    await show({ message, color: "red", clearable, timeout, addedAt: Date.now() });
  }

  async function warn(message: string, clearable = true, timeout = defaultTimeout) {
    await show({ message, color: "orange", clearable, timeout, addedAt: Date.now() });
  }

  function remove(notification: Notification) {
    notifications.value.delete(notification);
  }

  function pause(notification: Notification, paused: boolean) {
    notification.paused = paused;
  }

  return { notifications, activeDialog, openDialog, closeDialog, show, remove, success, error, fromError, warn, pause };
});
