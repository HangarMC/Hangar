<script lang="ts" setup>
import type { HangarProjectFlag } from "#shared/types/backend";

const props = defineProps<{
  flag: HangarProjectFlag;
  sendToReporter: boolean;
}>();

const i18n = useI18n();
const router = useRouter();

const content = ref<string>("");
const warning = ref<boolean>(false);

async function submit() {
  try {
    await useInternalApi(`flags/${props.flag.id}/notify`, "post", {
      warning: warning.value,
      toReporter: props.sendToReporter,
      content: content.value,
    });
    content.value = "";
    router.go(0);
  } catch (err) {
    handleRequestError(err);
  }
}
</script>

<template>
  <Modal
    :title="
      sendToReporter
        ? i18n.t('flagReview.notification.reporterTitle', [flag.reportedByName])
        : i18n.t('flagReview.notification.projectTitle', [flag.projectNamespace.slug])
    "
    window-classes="w-150"
  >
    <template #default>
      <span v-if="!sendToReporter">Note that changing the visibility already sends a notification to the project's members.</span>
      <InputTextarea v-model.trim="content" rows="2" :maxlength="1000" counter :label="i18n.t('flagReview.notification.prompt')" class="pb-2" />
      <InputCheckbox v-model="warning" :label="i18n.t('flagReview.notification.asWarning')" />
    </template>
    <template #activator="{ on }">
      <Button v-bind="$attrs" class="mr-1" v-on="on">
        <IconMdiComment />
        {{ i18n.t(sendToReporter ? "flagReview.notification.reporterButton" : "flagReview.notification.button") }}
      </Button>
    </template>
    <template #footer="{ on }">
      <Button variant="ghost" tone="neutral" v-on="on">{{ i18n.t("general.cancel") }}</Button>
      <Button :disabled="content.length === 0" @click="submit">{{ i18n.t("general.submit") }}</Button>
    </template>
  </Modal>
</template>
