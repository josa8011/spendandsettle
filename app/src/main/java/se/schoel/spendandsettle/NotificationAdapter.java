package se.schoel.spendandsettle;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class NotificationAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;

    interface OnSendClickListener {
        void onSendClick(long id, long timestamp, String amount, String purpose);
    }

    interface OnDeleteListener {
        void onDelete(long id);
    }

    interface OnEditListener {
        void onEdit(long id, String text, String amount);
    }

    interface OnDoneClickListener {
        void onDone(long id, boolean currentlyDone, String text, String amount);
    }

    private List<Object> items = new ArrayList<>();
    private final OnSendClickListener listener;
    private final OnDeleteListener deleteListener;
    private final OnEditListener editListener;
    private final OnDoneClickListener doneListener;

    public NotificationAdapter(List<SavedNotification> notifications,
                               OnSendClickListener listener,
                               OnDeleteListener deleteListener,
                               OnEditListener editListener,
                               OnDoneClickListener doneListener) {
        this.listener = listener;
        this.deleteListener = deleteListener;
        this.editListener = editListener;
        this.doneListener = doneListener;
        setItems(notifications);
    }

    public void setItems(List<SavedNotification> notifications) {
        items = buildGroupedList(notifications);
        notifyDataSetChanged();
    }

    private List<Object> buildGroupedList(List<SavedNotification> notifications) {
        List<Object> result = new ArrayList<>();
        SimpleDateFormat dayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        String lastDay = null;

        for (SavedNotification n : notifications) {
            String day = dayKey.format(new Date(n.timestamp));
            if (!day.equals(lastDay)) {
                result.add(formatDateHeader(n.timestamp));
                lastDay = day;
            }
            result.add(n);
        }
        return result;
    }

    private String formatDateHeader(long timestamp) {
        Calendar item = Calendar.getInstance();
        item.setTimeInMillis(timestamp);

        Calendar today = Calendar.getInstance();
        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);

        if (isSameDay(item, today)) return "Idag";
        if (isSameDay(item, yesterday)) return "Igår";

        return new SimpleDateFormat("d MMMM yyyy", new Locale("sv")).format(new Date(timestamp));
    }

    private boolean isSameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position) instanceof String ? TYPE_HEADER : TYPE_ITEM;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderViewHolder(inflater.inflate(R.layout.item_notification_header, parent, false));
        }
        return new ItemViewHolder(inflater.inflate(R.layout.item_notification, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof HeaderViewHolder) {
            ((HeaderViewHolder) holder).headerText.setText((String) items.get(position));
            return;
        }

        SavedNotification n = (SavedNotification) items.get(position);
        ItemViewHolder vh = (ItemViewHolder) holder;

        vh.amountInput.setText(n.parsedAmount != null ? n.parsedAmount : "");
        vh.messageInput.setText(n.text != null ? n.text : "");

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        vh.timeText.setText(sdf.format(new Date(n.timestamp)));

        boolean editable = !n.isSent;
        vh.amountInput.setEnabled(editable);
        vh.messageInput.setEnabled(editable);

        if (editable) {
            View.OnFocusChangeListener saveOnFocusLost = (v, hasFocus) -> {
                if (!hasFocus) {
                    editListener.onEdit(
                            n.id,
                            vh.messageInput.getText().toString(),
                            vh.amountInput.getText().toString()
                    );
                }
            };
            vh.messageInput.setOnFocusChangeListener(saveOnFocusLost);
            vh.amountInput.setOnFocusChangeListener(saveOnFocusLost);
        } else {
            vh.messageInput.setOnFocusChangeListener(null);
            vh.amountInput.setOnFocusChangeListener(null);
        }

        vh.itemView.setOnLongClickListener(v -> {
            deleteListener.onDelete(n.id);
            return true;
        });

        if (n.isSent) {
            vh.itemView.setBackgroundColor(0xFFC8E6C9); // light green
            vh.statusBadge.setVisibility(View.VISIBLE);
            vh.statusBadge.setText("Skickat");
            vh.statusBadge.setTextColor(0xFF2E7D32);
            vh.sendButton.setText("Skickat");
            vh.sendButton.setEnabled(false);
            vh.sendButton.setOnClickListener(null);
            vh.doneButton.setEnabled(false);
            vh.doneButton.setOnClickListener(null);
        } else if (n.isDone) {
            vh.itemView.setBackgroundColor(0xFFC8E6C9);
            vh.statusBadge.setVisibility(View.VISIBLE);
            vh.statusBadge.setText("Klar");
            vh.statusBadge.setTextColor(0xFF616161);
            vh.sendButton.setEnabled(false);
            vh.sendButton.setText("Skicka till SettleUp");
            vh.sendButton.setOnClickListener(null);
            vh.doneButton.setText("Lås upp");
            vh.doneButton.setEnabled(true);
            vh.doneButton.setOnClickListener(v ->
                    doneListener.onDone(n.id, true,
                            vh.messageInput.getText().toString(),
                            vh.amountInput.getText().toString()));
        } else {
            vh.itemView.setBackgroundColor(0xFFFFFFFF); // white
            vh.statusBadge.setVisibility(View.GONE);
            vh.sendButton.setText("Skicka till SettleUp");
            vh.sendButton.setEnabled(true);
            vh.sendButton.setOnClickListener(v ->
                    listener.onSendClick(
                            n.id,
                            n.timestamp,
                            vh.amountInput.getText().toString().trim(),
                            vh.messageInput.getText().toString().trim()
                    )
            );
            vh.doneButton.setText("Klar");
            vh.doneButton.setEnabled(true);
            vh.doneButton.setOnClickListener(v ->
                    doneListener.onDone(n.id, false,
                            vh.messageInput.getText().toString(),
                            vh.amountInput.getText().toString()));
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        final TextView headerText;
        HeaderViewHolder(View v) {
            super(v);
            headerText = (TextView) v;
        }
    }

    static class ItemViewHolder extends RecyclerView.ViewHolder {
        final EditText amountInput;
        final EditText messageInput;
        final TextView timeText;
        final TextView statusBadge;
        final Button doneButton;
        final Button sendButton;

        ItemViewHolder(View v) {
            super(v);
            amountInput = v.findViewById(R.id.amountInput);
            messageInput = v.findViewById(R.id.messageInput);
            timeText = v.findViewById(R.id.dateText);
            statusBadge = v.findViewById(R.id.statusBadge);
            doneButton = v.findViewById(R.id.doneButton);
            sendButton = v.findViewById(R.id.sendButton);
        }
    }
}
