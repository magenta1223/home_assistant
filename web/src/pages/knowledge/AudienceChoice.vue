<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query';
import { IonCheckbox, IonItem, IonLabel, IonList, IonSegment, IonSegmentButton } from '@ionic/vue';
import ListSkeleton from '../../layout/ListSkeleton.vue';
import LoadFailure from '../../layout/LoadFailure.vue';
import { failureMessage } from '../../format';
import { membersQuery } from '../../queries';
import type { Audience } from './audience';

/** Who may see a record: everyone in the household, or the household members ticked in allowedUserIds. */
const audience = defineModel<Audience>('audience', { required: true });
const allowedUserIds = defineModel<string[]>('allowedUserIds', { required: true });

const { data: members, error: membersError, refetch: reloadMembers } = useQuery(membersQuery);

function toggleAllowed(userId: string, allowed: boolean) {
  allowedUserIds.value = allowed ? [...allowedUserIds.value, userId] : allowedUserIds.value.filter((id) => id !== userId);
}
</script>

<template>
  <ion-segment v-model="audience">
    <ion-segment-button value="restricted"><ion-label>골라서</ion-label></ion-segment-button>
    <ion-segment-button value="household"><ion-label>가족 공개</ion-label></ion-segment-button>
  </ion-segment>
  <template v-if="audience === 'restricted'">
    <load-failure v-if="membersError" :message="failureMessage(membersError)" @retry="reloadMembers" />
    <list-skeleton v-else-if="!members" :rows="2" class="flush" />
    <ion-list v-if="members" inset class="flush">
      <ion-item v-for="member in members" :key="member.userId">
        <ion-checkbox
          :checked="allowedUserIds.includes(member.userId)"
          justify="space-between"
          @ion-change="toggleAllowed(member.userId, $event.detail.checked)"
        >{{ member.name }}</ion-checkbox>
      </ion-item>
    </ion-list>
  </template>
</template>

<style scoped>
/* Outranks Ionic's .list-ios.list-inset margin, which the built app loads after this component's styles. */
ion-list.flush { margin-inline: 0; }
ion-segment { margin-bottom: 4px; }
</style>
